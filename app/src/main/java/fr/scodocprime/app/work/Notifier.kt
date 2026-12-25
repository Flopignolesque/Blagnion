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
import fr.scodocprime.app.data.statusLabel
import fr.scodocprime.app.data.toD
import fr.scodocprime.app.ui.Themes
import fr.scodocprime.app.ui.fmt

object Notifier {
    private const val CHANNEL_NOTES = "notes"
    private const val CHANNEL_INFO = "info"
    private const val ID_AUTH = 1
    private const val ID_SUMMARY = 2
    private const val CHANNEL_MAIL = "mails"
    private const val ID_MAIL_SUMMARY = 3
    private const val ID_MAIL_TROUBLE = 4
    private const val CHANNEL_DL = "downloads"
    private const val MAIL_TROUBLE = "La messagerie refuse la connexion. Désactive puis réactive l'option dans les paramètres."
    private const val MAIL_NO_ACCOUNT = "Il faut tes identifiants enregistrés et la reconnexion automatique, à activer dans les paramètres."
    const val EXTRA_OPEN_NEWS = "open_news"
    const val EXTRA_OPEN_NOTE = "open_note"
    const val EXTRA_OPEN_SEM = "open_sem"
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
        nm.deleteNotificationChannel("paris")
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_INFO, "Connexion", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Session expirée ou identifiants refusés"
            }
        )
    }

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun hideDetails(ctx: Context): Boolean = Prefs(ctx).let { !it.notesOnLockScreen || it.lockEnabled }

    private fun detailVisibility(ctx: Context): Int =
        if (hideDetails(ctx)) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PUBLIC

    private fun openApp(ctx: Context, news: Boolean): PendingIntent = PendingIntent.getActivity(
        ctx, if (news) 1 else 0,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_NEWS, news),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openNote(ctx: Context, n: NoteEvent): PendingIntent = PendingIntent.getActivity(
        ctx, "${n.semId}/${n.key}".hashCode(),
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_NOTE, n.key).putExtra(EXTRA_OPEN_SEM, n.semId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openMail(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 2,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_MAIL, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private const val GROUP_MAILS = "fr.scodocprime.MAILS"
    private const val GROUP_NOTES = "fr.scodocprime.NOTES"

    private fun posted(ctx: Context, group: String): List<Int> = runCatching {
        NotificationManagerCompat.from(ctx).activeNotifications.filter { it.notification.group == group }.map { it.id }
    }.getOrDefault(emptyList())

    fun clearRead(ctx: Context, events: List<NoteEvent>) {
        val nm = NotificationManagerCompat.from(ctx)
        val unread = events.filter { !it.read }.map { it.key.hashCode() }.toSet()
        val notes = posted(ctx, GROUP_NOTES) - ID_SUMMARY
        notes.filter { it !in unread }.forEach { nm.cancel(it) }
        if (notes.none { it in unread }) nm.cancel(ID_SUMMARY)
    }

    fun clearMails(ctx: Context) {
        val nm = NotificationManagerCompat.from(ctx)
        posted(ctx, GROUP_MAILS).forEach { nm.cancel(it) }
    }

    fun clearDetails(ctx: Context) {
        clearMails(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        posted(ctx, GROUP_NOTES).forEach { nm.cancel(it) }
    }

    fun clearAuth(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_AUTH)

    private fun mailBase(ctx: Context, title: String) = NotificationCompat.Builder(ctx, CHANNEL_MAIL)
        .setSmallIcon(R.drawable.ic_stat_note)
        .setContentTitle(title)
        .setAutoCancel(true)
        .setGroup(GROUP_MAILS)
        .setContentIntent(openMail(ctx))

    fun mailNotification(ctx: Context, title: String, text: String?): NotificationCompat.Builder =
        mailBase(ctx, title)
            .setContentText(text)
            .setVisibility(detailVisibility(ctx))
            .setPublicVersion(mailBase(ctx, "Nouveau mail").build())

    @SuppressLint("MissingPermission")
    fun notifyMails(ctx: Context, mails: List<fr.scodocprime.app.mail.Mail>, hidden: Boolean) {
        if (!canPost(ctx) || mails.isEmpty()) return
        ensureChannels(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val label = if (mails.size == 1) "Nouveau mail" else "${mails.size} nouveaux mails"
        when {
            hidden -> nm.notify(ID_MAIL_SUMMARY, mailBase(ctx, label).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).build())
            mails.size <= 3 -> mails.forEach { nm.notify("mail-${it.id}".hashCode(), mailNotification(ctx, it.from, it.subject).build()) }
            else -> nm.notify("mail-many".hashCode(), mailNotification(ctx, label, mails.map { it.from }.distinct().take(4).joinToString(", ")).build())
        }
        if (!hidden && hideDetails(ctx)) nm.notify(
            ID_MAIL_SUMMARY,
            mailBase(ctx, label).setContentText("Ouvre Blagnion pour ${if (mails.size == 1) "le" else "les"} voir").setGroupSummary(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).build(),
        )
    }

    @SuppressLint("MissingPermission")
    fun notifyMailTrouble(ctx: Context, noAccount: Boolean) {
        if (!canPost(ctx)) return
        ensureChannels(ctx)
        val text = if (noAccount) MAIL_NO_ACCOUNT else MAIL_TROUBLE
        NotificationManagerCompat.from(ctx).notify(ID_MAIL_TROUBLE, NotificationCompat.Builder(ctx, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle("Notifs de mails interrompues")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, false))
            .build())
    }

    @SuppressLint("MissingPermission")
    fun notifyNotes(ctx: Context, notes: List<NoteEvent>) {
        if (!canPost(ctx) || notes.isEmpty()) return
        ensureChannels(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val group = GROUP_NOTES
        val prefs = Prefs(ctx)
        val vocab = Themes.byId(prefs.activeTheme).vocab
        val hide = hideDetails(ctx)
        val summed = notes.size > 1 || hide
        val visibility = if (hide) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PUBLIC
        fun hidden(title: String) = NotificationCompat.Builder(ctx, CHANNEL_NOTES)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle(title)
            .setGroup(group)
            .setContentIntent(openApp(ctx, true))
            .build()
        if (!prefs.lockEnabled) notes.take(6).forEach { n ->
            val v = fmt(n.value)
            val graded = n.value.toD() != null
            val text = buildString {
                append(if (graded) vocab.notifText(n.description, v) else "${n.description}\u00A0: ${statusLabel(n.value)}")
                n.moy?.let { append(" (moy. promo ").append(fmt(it)).append(")") }
            }
            val title = when {
                !graded -> "Relevé mis à jour · ${n.moduleCode}"
                n.changed -> "Note modifiée · ${n.moduleCode}"
                else -> vocab.notifTitle(n.moduleCode, v)
            }
            val notif = NotificationCompat.Builder(ctx, CHANNEL_NOTES)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText("${n.moduleTitre}\n$text"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setGroup(group)
                .setGroupAlertBehavior(if (summed) NotificationCompat.GROUP_ALERT_SUMMARY else NotificationCompat.GROUP_ALERT_ALL)
                .setVisibility(visibility)
                .setPublicVersion(hidden("Nouvelle note"))
                .setContentIntent(openNote(ctx, n))
                .build()
            nm.notify(n.key.hashCode(), notif)
        }
        if (summed) {
            val label = if (notes.size == 1) "Nouvelle note" else "${notes.size} nouvelles notes"
            val summary = NotificationCompat.Builder(ctx, CHANNEL_NOTES)
                .setSmallIcon(R.drawable.ic_stat_note)
                .setContentTitle(label)
                .setContentText(if (hide) "Ouvre Blagnion pour ${if (notes.size == 1) "la" else "les"} voir" else notes.map { it.moduleCode }.distinct().joinToString(", "))
                .setGroup(group)
                .setGroupSummary(!prefs.lockEnabled)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPublicVersion(hidden(label))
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
        val text = if (badCredentials) "Ton mot de passe a changé\u00A0? Ouvre l'appli et tape le nouveau pour continuer à recevoir les notes."
        else "Ouvre l'appli pour te reconnecter et continuer à recevoir les notes."
        val notif = NotificationCompat.Builder(ctx, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle(if (badCredentials) "Mot de passe refusé" else "Session ScoDoc expirée")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, false))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_AUTH, notif)
    }

    @SuppressLint("MissingPermission")
    fun downloadProgress(ctx: Context, id: Int, name: String?, done: Long, total: Long): Boolean {
        if (!canPost(ctx)) return false
        ensureChannels(ctx)
        val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
        NotificationManagerCompat.from(ctx).notify(id, NotificationCompat.Builder(ctx, CHANNEL_DL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(name ?: "Téléchargement")
            .setContentText(if (total > 0) "Téléchargement… $pct\u00A0%" else "Téléchargement…")
            .setProgress(100, pct, total <= 0)
            .setVisibility(detailVisibility(ctx))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun downloadDone(ctx: Context, id: Int, name: String, uri: android.net.Uri, mime: String): Boolean {
        if (!canPost(ctx) || fr.scodocprime.app.ui.site.isApp(mime, name)) return false
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        NotificationManagerCompat.from(ctx).notify(id, NotificationCompat.Builder(ctx, CHANNEL_DL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(name)
            .setContentText("Téléchargement terminé · appuie pour ouvrir")
            .setVisibility(detailVisibility(ctx))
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
            .setVisibility(detailVisibility(ctx))
            .setAutoCancel(true)
            .build())
        return true
    }
}
