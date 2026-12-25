package fr.scodocprime.app.work

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import fr.scodocprime.app.data.AuthRequiredException
import fr.scodocprime.app.data.BadCredentialsException
import fr.scodocprime.app.data.CasStepException
import fr.scodocprime.app.data.CredentialStore
import fr.scodocprime.app.data.LoginRetryException
import fr.scodocprime.app.data.Parser
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.data.ScodocClient
import fr.scodocprime.app.data.Session
import fr.scodocprime.app.data.Tracker
import fr.scodocprime.app.mail.MailAccess
import fr.scodocprime.app.mail.MailResult
import fr.scodocprime.app.mail.newMails
import java.io.IOException
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class NotesWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = Prefs(ctx)
        if (prefs.loggedOut || !prefs.hasCachedNotes() && !CredentialStore(prefs).has()) return Result.success()
        val epoch = Session.epoch
        val why = if (prefs.notifEnabled) checkNotes(ctx, prefs, epoch) else Why.Ok
        val mails = if (prefs.mailNotif) checkMail(ctx, prefs, epoch, inputData.getBoolean(ASKED, false)) else 0
        return if (why == Why.Down) Result.retry() else Result.success(workDataOf(WHY to why.name, MAILS to (mails ?: SILENT)))
    }

    private suspend fun checkNotes(ctx: Context, prefs: Prefs, epoch: Int): Why {
        fun gone() = prefs.loggedOut || epoch != Session.epoch
        return try {
            val client = ScodocClient(ctx, prefs.baseUrl, CredentialStore(prefs).forAutoLogin(), epoch = epoch)
            val (sems, raw) = client.semestres()
            if (gone()) return Why.Ok
            prefs.cacheSemestres(raw)
            val watched = Parser.watched(sems)
            watched.forEachIndexed { i, sem ->
                val json = try {
                    client.releve(sem.id)
                } catch (e: IOException) {
                    if (i == 0) throw e else return@forEachIndexed
                }
                if (gone()) return Why.Ok
                Tracker.store(prefs, sem.id, json, Parser.releve(json), seenByUser = false)
                if (i == 0) prefs.lastCheck = System.currentTimeMillis()
            }
            prefs.authExpiredNotified = false
            Notifier.clearAuth(ctx)
            flushPending(ctx, prefs)
            Why.Ok
        } catch (e: LoginRetryException) {
            Why.Down
        } catch (e: AuthRequiredException) {
            if (!gone() && !prefs.authExpiredNotified && !quietNow(prefs)) {
                Notifier.notifyAuth(ctx, e is BadCredentialsException)
                prefs.authExpiredNotified = true
            }
            when (e) {
                is BadCredentialsException -> Why.Password
                is CasStepException -> Why.Step
                else -> Why.Session
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Why.Down
        }
    }

    private suspend fun checkMail(ctx: Context, prefs: Prefs, epoch: Int, asked: Boolean): Int? {
        if (prefs.loggedOut || !asked && quietNow(prefs)) return 0
        val r = MailAccess.read(ctx, prefs, 20, epoch)
        if (prefs.loggedOut || epoch != Session.epoch || !prefs.mailNotif) return 0
        when (r) {
            is MailResult.Ok -> {
                prefs.mailTroubleNotified = false
                val fresh = newMails(r.mails, prefs.mailLastSeen)
                prefs.mailLastSeen = maxOf(prefs.mailLastSeen, r.mails.maxOfOrNull { it.date } ?: 0L)
                Notifier.notifyMails(ctx, fresh, hidden = prefs.lockEnabled)
                return fresh.size
            }
            MailResult.Offline -> return null
            else -> if (!prefs.mailTroubleNotified) {
                prefs.mailTroubleNotified = true
                Notifier.notifyMailTrouble(ctx, noAccount = r == MailResult.NoCredentials)
            }
        }
        return null
    }

    enum class Why { Ok, Offline, Session, Password, Step, Down }

    data class Check(val why: Why, val mails: Int? = 0)

    companion object {
        private const val PERIODIC = "notes-check"
        private const val NOW = "notes-check-now"
        private const val WHY = "why"
        private const val MAILS = "mails"
        private const val ASKED = "asked"
        private const val SILENT = -1
        private const val NOW_WAIT_MS = 40_000L
        private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        private fun quietNow(prefs: Prefs) = prefs.isQuietNow(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

        private fun online(ctx: Context): Boolean {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        fun flushPending(ctx: Context, prefs: Prefs) {
            if (quietNow(prefs)) return
            val pending = prefs.events().filter { !it.notified && !it.read }.toSet()
            if (pending.isEmpty()) return
            Notifier.notifyNotes(ctx, pending.toList())
            prefs.updateEvents { l -> l.map { if (it in pending) it.copy(notified = true) else it } }
        }

        fun schedule(ctx: Context, minutes: Int) {
            val req = PeriodicWorkRequestBuilder<NotesWorker>(minutes.toLong().coerceAtLeast(15), TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        suspend fun runNow(ctx: Context): Check = if (!online(ctx)) Check(Why.Offline) else try {
            val wm = WorkManager.getInstance(ctx)
            val req = OneTimeWorkRequestBuilder<NotesWorker>().setConstraints(constraints).setInputData(workDataOf(ASKED to true)).build()
            wm.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
            val end = withTimeoutOrNull(NOW_WAIT_MS) {
                wm.getWorkInfoByIdFlow(req.id).filterNotNull()
                    .first { it.state.isFinished || (it.runAttemptCount > 0 && it.state == WorkInfo.State.ENQUEUED) }
            }
            if (end?.state?.isFinished != true) wm.cancelWorkById(req.id)
            if (end?.state != WorkInfo.State.SUCCEEDED) Check(Why.Down)
            else Check(Why.entries.firstOrNull { it.name == end.outputData.getString(WHY) } ?: Why.Ok, end.outputData.getInt(MAILS, 0).takeIf { it != SILENT })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Check(Why.Down)
        }

        fun cancel(ctx: Context) {
            WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
        }
    }
}
