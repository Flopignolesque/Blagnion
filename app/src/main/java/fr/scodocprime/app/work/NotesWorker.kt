package fr.scodocprime.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.scodocprime.app.data.AuthRequiredException
import fr.scodocprime.app.data.BadCredentialsException
import fr.scodocprime.app.data.CredentialStore
import fr.scodocprime.app.data.Parser
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.data.ScodocClient
import fr.scodocprime.app.data.Tracker
import fr.scodocprime.app.mail.MailAccess
import fr.scodocprime.app.mail.MailResult
import fr.scodocprime.app.mail.newMails
import java.util.Calendar
import java.util.concurrent.TimeUnit

class NotesWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = Prefs(ctx)
        if (prefs.loggedOut) return Result.success()
        val result = if (prefs.notifEnabled) checkNotes(ctx, prefs) else Result.success()
        if (prefs.mailNotif) checkMail(ctx, prefs)
        return result
    }

    private suspend fun checkNotes(ctx: Context, prefs: Prefs): Result {
        return try {
            val client = ScodocClient(ctx, prefs.baseUrl, CredentialStore(prefs).forAutoLogin())
            val (sems, raw) = client.semestres()
            if (prefs.loggedOut) return Result.success()
            prefs.cacheSemestres(raw)
            val sem = Parser.current(sems) ?: return Result.success()
            val json = client.releve(sem.id)
            if (prefs.loggedOut) return Result.success()
            prefs.cacheReleve(sem.id, json.toString())
            val releve = Parser.releve(json)
            Tracker.update(prefs, sem.id, releve, seenByUser = false)
            prefs.authExpiredNotified = false
            prefs.lastCheck = System.currentTimeMillis()
            flushPending(ctx, prefs)
            Result.success()
        } catch (e: fr.scodocprime.app.data.ServerDownException) {
            Result.retry()
        } catch (e: fr.scodocprime.app.data.LoginRetryException) {
            Result.retry()
        } catch (e: AuthRequiredException) {
            if (!prefs.loggedOut && !prefs.authExpiredNotified) {
                Notifier.notifyAuth(ctx, e is BadCredentialsException)
                prefs.authExpiredNotified = true
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private suspend fun checkMail(ctx: Context, prefs: Prefs) {
        if (prefs.loggedOut) return
        if (prefs.isQuietNow(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) return
        when (val r = MailAccess.read(ctx, prefs, 20)) {
            is MailResult.Ok -> {
                prefs.mailTroubleNotified = false
                val fresh = newMails(r.mails, prefs.mailLastSeen)
                prefs.mailLastSeen = maxOf(prefs.mailLastSeen, r.mails.maxOfOrNull { it.date } ?: 0L)
                Notifier.notifyMails(ctx, fresh, hidden = prefs.lockEnabled)
            }
            MailResult.Offline -> {}
            else -> if (!prefs.mailTroubleNotified) {
                prefs.mailTroubleNotified = true
                Notifier.notifyMailTrouble(ctx)
            }
        }
    }

    companion object {
        private const val PERIODIC = "notes-check"
        private const val NOW = "notes-check-now"
        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun flushPending(ctx: Context, prefs: Prefs) {
            if (prefs.isQuietNow(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) return
            val events = prefs.events()
            val pending = events.filter { !it.notified && !it.read }
            if (pending.isEmpty()) return
            Notifier.notifyNotes(ctx, pending)
            prefs.saveEvents(events.map { if (!it.notified) it.copy(notified = true) else it })
        }

        fun schedule(ctx: Context, minutes: Int) {
            val req = PeriodicWorkRequestBuilder<NotesWorker>(minutes.toLong().coerceAtLeast(15), TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun runNow(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<NotesWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
        }
    }
}
