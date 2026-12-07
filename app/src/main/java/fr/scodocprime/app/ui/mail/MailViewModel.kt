package fr.scodocprime.app.ui.mail

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.scodocprime.app.data.AuthRequiredException
import fr.scodocprime.app.data.CredentialStore
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.mail.Mail
import fr.scodocprime.app.mail.MailBody
import fr.scodocprime.app.mail.PartageClient
import fr.scodocprime.app.mail.parseInbox
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class MailStatus { Idle, Loading, Ready, Offline, Auth }

class MailViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)

    var base by mutableStateOf(prefs.partageBase)
        private set
    var mails by mutableStateOf(cached())
        private set
    var status by mutableStateOf(if (mails.isEmpty()) MailStatus.Idle else MailStatus.Ready)
        private set
    var read by mutableStateOf(prefs.mailRead)
        private set

    /** Mail ouvert : id → corps (null = en cours, erreur = message). */
    var openId by mutableStateOf<String?>(null)
        private set
    var body by mutableStateOf<MailBody?>(null)
        private set
    var bodyError by mutableStateOf<String?>(null)
        private set

    val unread: Int get() = mails.count { it.unread && it.id !in read }

    private var job: Job? = null

    private fun cached(): List<Mail> = prefs.mailCache?.let { runCatching { parseInbox(it) }.getOrNull() } ?: emptyList()
    private fun client() = base?.let { PartageClient(getApplication(), it, CredentialStore(prefs).forAutoLogin()) }

    fun isUnread(m: Mail) = m.unread && m.id !in read

    fun refresh() {
        val c = client() ?: return
        if (job?.isActive == true) return
        status = MailStatus.Loading
        job = viewModelScope.launch {
            status = try {
                val json = c.inboxJson()
                val list = parseInbox(json)
                prefs.mailCache = json
                prefs.mailCachedAt = System.currentTimeMillis()
                list.maxOfOrNull { it.date }?.let { if (it > prefs.mailLastSeen) prefs.mailLastSeen = it }
                // On oublie les mails lus qui ne sont plus dans la boîte.
                val ids = list.map { it.id }.toSet()
                read = read.filter { it in ids }.toSet().also { prefs.mailRead = it }
                mails = list
                MailStatus.Ready
            } catch (e: AuthRequiredException) {
                MailStatus.Auth
            } catch (e: Exception) {
                MailStatus.Offline
            }
        }
    }

    /** Le webmail a été reconnu pendant la navigation dans l'ENT. */
    fun setBase(origin: String) {
        prefs.partageBase = origin
        base = origin
        refresh()
    }

    fun forget() {
        prefs.partageBase = null
        prefs.mailCache = null
        prefs.mailLastSeen = 0L
        base = null
        mails = emptyList()
        status = MailStatus.Idle
    }

    fun open(id: String) {
        read = read + id
        prefs.mailRead = read
        if (openId == id && body != null) return
        openId = id
        body = null
        bodyError = null
        val c = client() ?: return
        viewModelScope.launch {
            try {
                body = c.message(id)
            } catch (e: AuthRequiredException) {
                bodyError = "Session du webmail expirée : actualise la liste des mails pour te reconnecter."
            } catch (e: Exception) {
                bodyError = "Impossible d'ouvrir ce mail (${e.message ?: "réseau"})."
            }
        }
    }

    fun webmailUrl(): String = base ?: ""

    companion object {
        fun originOf(url: String?): String? {
            val u = runCatching { Uri.parse(url) }.getOrNull() ?: return null
            if (u.scheme != "https" || u.host.isNullOrEmpty()) return null
            return "https://${u.host}" + if (u.port > 0 && u.port != 443) ":${u.port}" else ""
        }
    }
}
