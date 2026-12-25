package fr.scodocprime.app.ui

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.scodocprime.app.BuildConfig
import fr.scodocprime.app.data.AppUpdate
import fr.scodocprime.app.data.AuthRequiredException
import fr.scodocprime.app.data.BadCredentialsException
import fr.scodocprime.app.data.CasStepException
import fr.scodocprime.app.data.CredentialStore
import fr.scodocprime.app.data.Credentials
import fr.scodocprime.app.data.DEFAULT_URL
import fr.scodocprime.app.data.KnownSites
import fr.scodocprime.app.data.LoginRetryException
import fr.scodocprime.app.data.NavItem
import fr.scodocprime.app.data.NavLayout
import fr.scodocprime.app.data.NoReportException
import fr.scodocprime.app.data.NoteEvent
import fr.scodocprime.app.data.Parser
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.data.Releve
import fr.scodocprime.app.data.ScodocClient
import fr.scodocprime.app.data.Semestre
import fr.scodocprime.app.data.ServerDownException
import fr.scodocprime.app.data.Session
import fr.scodocprime.app.data.Simulated
import fr.scodocprime.app.data.Tracker
import fr.scodocprime.app.data.Updates
import fr.scodocprime.app.data.netMessage
import fr.scodocprime.app.data.seenOnPage
import fr.scodocprime.app.data.shortSem
import fr.scodocprime.app.data.shouldRefresh
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.displayWeekFor
import fr.scodocprime.app.mail.MailAccess
import fr.scodocprime.app.mail.MailResult
import fr.scodocprime.app.ui.edt.EdtViewModel
import fr.scodocprime.app.work.AppInstaller
import fr.scodocprime.app.work.InstallCancelled
import fr.scodocprime.app.work.NotesWorker
import fr.scodocprime.app.work.NotesWorker.Why
import fr.scodocprime.app.work.Notifier
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class Screen { Login, Main }
enum class Tab { Home, Notes, News, Absences, Edt, Exams, Mail, Iris, More }
enum class SortMode(val label: String) { Code("Code"), Moyenne("Moyenne"), Recent("Dernière note") }

sealed interface Route {
    data class ModuleDetail(val code: String, val eval: String? = null, val isNew: Boolean = false) : Route
    data class UeDetail(val code: String) : Route
    data object Settings : Route
    data object Themes : Route
    data class Simulator(val ueCode: String? = null) : Route
    data class EdtTimetable(
        val dept: String, val target: fr.scodocprime.app.edt.Target, val week: fr.scodocprime.app.edt.IsoWeek? = null, val day: fr.scodocprime.app.edt.DayRef? = null,
    ) : Route
    data object EdtSearch : Route
    data class Menu(val date: java.time.LocalDate) : Route
    data class EdtLister(val dept: String, val target: fr.scodocprime.app.edt.Target) : Route
}

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val creds = CredentialStore(prefs)

    var screen by mutableStateOf(
        if (!prefs.loggedOut && (prefs.hasCachedNotes() || creds.has())) Screen.Main else Screen.Login
    )
        private set
    private var currentTab by mutableStateOf(Tab.Home)
    var tab: Tab
        get() = currentTab
        set(v) {
            if (v != Tab.More) navEditing = false
            origin = null
            currentTab = v
        }
    private var origin by mutableStateOf<Tab?>(null)
    var navEditing by mutableStateOf(false)
        private set
    var navLayout by mutableStateOf(prefs.navLayout)
        private set
    var stack by mutableStateOf<List<Route>>(emptyList())
        private set

    val litPage: NavItem?
        get() = when (stack.firstOrNull()) {
            Route.Settings -> NavItem.Settings
            is Route.Simulator -> NavItem.Simulator
            is Route.Menu -> NavItem.Menu
            else -> null
        }?.takeIf { it in navLayout.bar }

    val covered: Boolean
        get() = screen == Screen.Main && when (stack.lastOrNull()) {
            null -> tab == Tab.Edt || tab == Tab.Exams || tab == Tab.Mail || tab == Tab.Iris
            is Route.EdtTimetable, is Route.EdtLister, is Route.Menu, Route.EdtSearch -> true
            else -> false
        }

    val litTab: Tab get() = origin?.takeIf { navLayout.bar.none { it.tab == tab } } ?: tab

    private fun shortcut(t: Tab) {
        val from = if (tab == t) origin else tab
        stack = emptyList()
        tab = t
        origin = from
    }

    fun openAbsences() = shortcut(Tab.Absences)

    var semestres by mutableStateOf<List<Semestre>>(emptyList())
        private set
    var selected by mutableStateOf<String?>(null)
        private set
    private var userPickedSem = false
    val topAsked = mutableStateMapOf<Tab, Int>()
    var shownCheck by mutableStateOf(0L)
        private set
    private var lastAttempt = 0L
    private var synced = 0L
    var releve by mutableStateOf<Releve?>(null)
        private set

    var sim by mutableStateOf(Simulated())
        private set
    private var simSaving: Job? = null

    private fun changeSim(s: Simulated) {
        if (s == sim) return
        sim = s
        val sem = selected ?: return
        simSaving?.cancel()
        simSaving = viewModelScope.launch {
            kotlinx.coroutines.delay(300)
            withContext(Dispatchers.IO) { prefs.saveSimulated(sem, s) }
        }
    }

    fun simulate(key: String, note: Double) {
        val real = releve?.modules?.any { m -> m.evaluations.any { it.key == key && it.hasNote } } == true
        changeSim(sim.put(key, note, real))
    }

    fun tryNote(keys: Collection<String>, note: Double) = changeSim(sim.tryOut(keys, note.coerceIn(0.0, 20.0)))

    fun forgetSimulated(keys: Collection<String>) = changeSim(sim.remove(keys))

    fun clearSimulation() = changeSim(Simulated())

    private fun loadSim() {
        val sem = selected
        val r = releve
        sim = if (sem == null || r == null) Simulated() else prefs.simulated(sem).keptFor(r)
    }

    var events by mutableStateOf(savedEvents())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var sessionProblem by mutableStateOf<String?>(null)
        private set

    val canLeaveLogin: Boolean get() = !prefs.loggedOut && (releve != null || semestres.isNotEmpty())

    fun reconnect() {
        savedRefused = hasCreds && prefs.credsRejected
        loginMessage = if (savedRefused) "Ton mot de passe a changé\u00A0? Tape le nouveau ici."
        else sessionProblem?.let { "$it. Reconnecte-toi pour mettre tes notes à jour." }
        loginError = null
        screen = Screen.Login
    }

    fun leaveLogin() {
        if (!canLeaveLogin) return
        webLogin = false
        loginError = null
        screen = Screen.Main
    }

    fun openWebLogin() {
        loginMessage = null
        loginError = null
        webLogin = true
    }

    fun closeWebLogin(msg: String? = null) {
        webLogin = false
        loginMessage = msg
    }

    fun dismissLoginMessage() {
        loginMessage = null
    }

    val unreadCount: Int get() = events.count { !it.read }
    val highlights: Set<String> get() = events.filter { !it.read }.map { it.key }.toSet()

    val repartitions = androidx.compose.runtime.mutableStateMapOf<String, Repart>()

    fun loadRepartition(evalId: String) {
        when (repartitions[evalId]) {
            is Repart.Data, Repart.TooFew, Repart.Loading -> return
            else -> {}
        }
        repartitions[evalId] = Repart.Loading
        val mine = Session.epoch
        viewModelScope.launch {
            val result = try {
                val notes = ScodocClient(app, prefs.baseUrl, creds.forAutoLogin()).listeNotes(evalId)
                if (notes == null || notes.size < 5) {
                    Repart.TooFew
                } else {
                    val bins = IntArray(21)
                    notes.forEach { bins[it.toInt().coerceIn(0, 20)]++ }
                    Repart.Data(bins.toList())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthRequiredException) {
                Repart.Session
            } catch (e: Exception) {
                Repart.Error
            }
            if (mine == Session.epoch) repartitions[evalId] = result
        }
    }

    var query by mutableStateOf("")
    var filter by mutableStateOf("all")
    var sort by mutableStateOf(SortMode.Code)

    var absFilter by mutableStateOf(0)

    var notifEnabled by mutableStateOf(prefs.notifEnabled)
        private set
    var freq by mutableStateOf(prefs.freqMinutes)
        private set
    var quietEnabled by mutableStateOf(prefs.quietEnabled)
        private set
    var quietStart by mutableStateOf(prefs.quietStart)
        private set
    var quietEnd by mutableStateOf(prefs.quietEnd)
        private set
    var autoLogin by mutableStateOf(prefs.autoLogin)
        private set
    var lockEnabled by mutableStateOf(prefs.lockEnabled)
        private set
    var lockDelay by mutableStateOf(prefs.lockDelaySec)
        private set
    var theme by mutableStateOf(prefs.theme)
        private set
    init {
        val hosts = prefs.extraCasHosts
        val kept = hosts intersect KnownSites.LOGIN_PAGES
        if (kept != hosts) prefs.extraCasHosts = kept
    }

    var mailRefreshTick by mutableStateOf(0)
    var irisRefreshTick by mutableStateOf(0)
    var edtRefreshTick by mutableStateOf(0)
    val edtFresh = mutableStateMapOf<Tab, Fresh>()
    var examLinks by mutableStateOf(prefs.examLinks)
        private set
    var groupPickAsked by mutableStateOf(false)

    fun pickGroup() {
        groupPickAsked = true
        stack = emptyList()
        tab = Tab.Edt
    }

    fun linkExam(key: String, code: String?) {
        val next = if (code == null) examLinks - key else examLinks + (key to code)
        prefs.examLinks = next
        examLinks = next
    }

    fun refreshEdt() {
        EdtViewModel.sharedClient(app).clearMemory()
        edtRefreshTick++
    }

    fun prefetchEdt() {
        val dept = prefs.edtDept ?: return
        val client = EdtViewModel.sharedClient(app)
        val week = displayWeekFor(LocalDate.now())
        viewModelScope.launch {
            try {
                client.groupIndex(dept)
                client.tutors(dept)
                client.courses(dept, week)
                client.courses(dept, addWeeks(week, 1))
            } catch (e: FlopError) {
            }
        }
    }

    suspend fun allReleves(): List<Releve> {
        val shown = releve
        val others = semestres.map { it.id }.filter { it != selected }.sortedByDescending { it.toLongOrNull() ?: 0L }
        return listOfNotNull(shown) + withContext(Dispatchers.IO) { others.mapNotNull { cachedReleve(it) } }
    }
    var activeTheme by mutableStateOf(Themes.byId(prefs.activeTheme).id.also { if (it != prefs.activeTheme) prefs.activeTheme = it })
        private set
    var kawaiiUnlocked by mutableStateOf(prefs.kawaiiUnlocked)
        private set

    fun unlockKawaii() {
        prefs.kawaiiUnlocked = true
        kawaiiUnlocked = true
        message = "Thème Kawaii débloqué, il t'attend dans les thèmes"
    }
    var baseUrl by mutableStateOf(prefs.baseUrl)
        private set
    var savedUser by mutableStateOf(creds.user())
        private set
    var hasCreds by mutableStateOf(savedUser != null && creds.has())
        private set

    private fun readCreds() {
        savedUser = creds.user()
        hasCreds = savedUser != null && creds.has()
    }

    var loginMessage by mutableStateOf<String?>(null)
        private set
    private var captured: Credentials? = null
    var askSaveCreds by mutableStateOf<Credentials?>(null)
        private set
    private var checkingLogin = false
    var webLogin by mutableStateOf(false)
        private set
    var loginBusy by mutableStateOf(false)
        private set
    var loginWithSavedBusy by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set
    var errorOnSaved by mutableStateOf(false)
        private set
    var savedRefused by mutableStateOf(prefs.credsRejected)
        private set

    init {
        runCatching { File(app.cacheDir, "export").deleteRecursively() }
        if (prefs.loggedOut) {
            wipe(keepUser = prefs.credPass == null && prefs.credUser != null)
        } else {
            runCatching { prefs.sealPersonal() }
            loadCache()
            if (screen == Screen.Main) refresh()
            if (prefs.notifEnabled || prefs.mailNotif) NotesWorker.schedule(app, prefs.freqMinutes)
        }
    }

    fun open(r: Route) {
        if (stack.lastOrNull() != r) stack = stack + r
    }

    fun openOrBack(r: Route, already: (Route) -> Boolean) {
        if (stack.getOrNull(stack.size - 2)?.let(already) == true) back() else open(r)
    }

    fun back(): Boolean {
        if (stack.isNotEmpty()) {
            stack = stack.dropLast(1)
            return true
        }
        if (navEditing) {
            navEditing = false
            return true
        }
        origin?.let {
            tab = it
            return true
        }
        if (navLayout.grid.any { it.tab == tab }) {
            tab = Tab.More
            return true
        }
        if (tab != Tab.Home) {
            tab = Tab.Home
            return true
        }
        return false
    }

    fun startNavEdit() {
        stack = emptyList()
        tab = Tab.More
        navEditing = true
    }

    fun stopNavEdit() {
        navEditing = false
    }

    fun updateNav(l: NavLayout) {
        prefs.navLayout = l
        navLayout = l
    }

    fun openNav(item: NavItem) {
        when (item) {
            NavItem.Settings -> stack = listOf(Route.Settings)
            NavItem.Simulator -> stack = listOf(Route.Simulator())
            NavItem.Menu -> stack = listOf(Route.Menu(java.time.LocalDate.now()))
            NavItem.News -> openNews()
            else -> item.tab?.let {
                if (stack.isEmpty() && tab == it) askTop(it)
                stack = emptyList()
                tab = it
            }
        }
    }

    private fun askTop(t: Tab) {
        topAsked[t] = (topAsked[t] ?: 0) + 1
    }

    fun backToTop() = askTop(tab)

    fun openMore() {
        stack = emptyList()
        tab = Tab.More
    }

    fun openMail() {
        stack = emptyList()
        tab = Tab.Mail
    }

    fun mailsSeen() = Notifier.clearMails(app)

    fun openNote(semId: String, key: String) {
        val e = savedEvents().firstOrNull { it.semId == semId && it.key == key }
        openNews()
        if (e != null) openEvent(e)
    }

    fun openNews() {
        shortcut(Tab.News)
        askTop(Tab.News)
        if (!historyCleared) events = savedEvents()
        viewModelScope.launch { syncCache() }
    }

    private class Cached(val semestres: List<Semestre>, val semId: String?, val releve: Releve?)

    private fun readCache(picked: String?): Cached {
        val sems = runCatching {
            prefs.cachedSemestres()?.trim()?.let { Parser.semestres(if (it.startsWith("[")) JSONArray(it) else JSONObject(it)) }
        }.getOrNull().orEmpty()
        val semId = picked?.takeIf { p -> sems.any { it.id == p } } ?: Parser.current(sems)?.id
        return Cached(sems, semId, semId?.let { cachedReleve(it) })
    }

    private fun checkedAt(semId: String?): Long =
        semId?.let { id -> prefs.checkedAt(id).takeIf { it > 0 } ?: prefs.lastCheck.takeIf { id == Parser.current(semestres)?.id } } ?: 0L

    private fun loadCache() {
        synced = prefs.lastCheck
        if (prefs.ownerUnsure) return
        val c = readCache(null)
        updateSemestres(c.semestres)
        selected = c.semId
        releve = c.releve
        shownCheck = checkedAt(c.semId)
        loadSim()
    }

    private suspend fun syncCache() {
        val check = prefs.lastCheck
        val known = synced
        if (prefs.loggedOut || prefs.ownerUnsure || check == 0L || check == known) return
        val picked = selected.takeIf { userPickedSem }
        val c = withContext(Dispatchers.IO) { readCache(picked) }
        if (prefs.loggedOut || synced != known || selected.takeIf { userPickedSem } != picked || c.semId == null) return
        synced = check
        updateSemestres(c.semestres)
        if (c.semId != selected || c.releve != null) {
            if (c.releve != releve) repartitions.clear()
            val moved = c.semId != selected
            selected = c.semId
            releve = c.releve
            if (moved) loadSim() else c.releve?.let { sim = sim.keptFor(it) }
        }
        if (!historyCleared) events = savedEvents()
        shownCheck = checkedAt(selected)
        if (check > lastAttempt) {
            error = null
            sessionProblem = null
        }
    }

    fun onForeground() {
        if (prefs.loggedOut) return
        viewModelScope.launch {
            syncCache()
            if (shouldRefresh(System.currentTimeMillis(), shownCheck, lastAttempt, sessionProblem != null)) refresh()
        }
    }

    private fun showSemestre(id: String?) {
        selected = id
        releve = id?.let { cachedReleve(it) }
        shownCheck = checkedAt(id)
        loadSim()
    }

    private fun savedEvents(): List<NoteEvent> = if (prefs.ownerUnsure) emptyList() else prefs.events()

    private fun cachedReleve(id: String): Releve? = if (prefs.ownerUnsure) null else try {
        prefs.cachedReleve(id)?.let { Parser.releve(JSONObject(it)) }
    } catch (_: Exception) {
        null
    }

    private fun updateSemestres(sems: List<Semestre>) {
        semestres = sems
        val now = Parser.current(sems) ?: return
        val before = prefs.openSem
        if (now.id == before || userPickedSem) return
        prefs.openSem = now.id
        if (before != null) message = "Ton semestre «\u00A0${shortSem(now.titre)}\u00A0» est ouvert"
    }

    private suspend fun fetchReleve(client: ScodocClient, semId: String, mine: Int): Releve = withContext(Dispatchers.IO) {
        val json = client.releve(semId)
        val r = Parser.releve(json)
        if (mine == Session.epoch && !prefs.loggedOut && !Tracker.store(prefs, semId, json, r, seenByUser = true)) forgetSites()
        r
    }

    private fun forgetSites() {
        val jar = fr.scodocprime.app.data.WebViewJar()
        listOf(fr.scodocprime.app.ui.site.MAIL_URL, fr.scodocprime.app.ui.site.IRIS_URL, "https://${fr.scodocprime.app.mail.MailSso.LOGIN_HOST}/").forEach { jar.forget(it) }
    }

    private suspend fun checkOthers(client: ScodocClient, sems: List<Semestre>, mine: Int) {
        for (s in Parser.watched(sems)) {
            if (s.id == selected) continue
            try {
                fetchReleve(client, s.id, mine)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        if (mine == Session.epoch && !prefs.loggedOut && !historyCleared) events = savedEvents()
    }

    fun refresh() {
        if (loading || prefs.loggedOut) return
        loading = true
        error = null
        lastAttempt = System.currentTimeMillis()
        val mine = Session.epoch
        fun gone() = mine != Session.epoch
        viewModelScope.launch {
            try {
                val client = ScodocClient(app, prefs.baseUrl, creds.forAutoLogin())
                val (sems, raw) = client.semestres()
                if (gone()) return@launch
                prefs.cacheSemestres(raw)
                updateSemestres(sems)
                while (true) {
                    if (gone()) return@launch
                    val semId = selected?.takeIf { s -> userPickedSem && sems.any { it.id == s } } ?: Parser.current(sems)?.id
                    if (semId != selected) showSemestre(semId)
                    if (semId == null) break
                    val r = try {
                        fetchReleve(client, semId, mine)
                    } catch (e: IOException) {
                        if (gone() || selected == semId) throw e
                        continue
                    }
                    if (gone()) return@launch
                    if (selected != semId) continue
                    if (r != releve) repartitions.clear()
                    val first = releve == null
                    releve = r
                    if (first) loadSim() else sim = sim.keptFor(r)
                    break
                }
                if (!historyCleared) events = savedEvents()
                examLinks = prefs.examLinks
                prefs.lastCheck = System.currentTimeMillis()
                synced = prefs.lastCheck
                shownCheck = checkedAt(selected)
                sessionOk()
                viewModelScope.launch { checkOthers(client, sems, mine) }
            } catch (e: Exception) {
                if (!gone()) showFailure(e)
            } finally {
                if (!gone()) loading = false
            }
        }
    }

    private fun showFailure(e: Exception) {
        when (e) {
            is ServerDownException -> error = "${e.message}${shownLast()}."
            is NoReportException -> error = "${e.message}."
            is BadCredentialsException -> sessionLost(Why.Password)
            is LoginRetryException -> error = "${e.message}${shownLast()}."
            is CasStepException -> sessionLost(Why.Step)
            is AuthRequiredException -> sessionLost(Why.Session)
            else -> error = "${Themes.byId(activeTheme).vocab.offline} (${netMessage(e)})${shownLast()}."
        }
    }

    private fun sessionLost(why: Why) {
        sessionProblem = when (why) {
            Why.Password -> "Mot de passe enregistré refusé"
            Why.Step -> "L'université demande une étape de connexion en plus"
            Why.Session -> "Session expirée"
            else -> return
        }
        savedRefused = why == Why.Password || prefs.credsRejected
    }

    private fun shownLast() = if (releve == null) "" else ", affichage des dernières données"

    fun selectSemestre(id: String) {
        if (id == selected) return
        userPickedSem = true
        stack = emptyList()
        showSemestre(id)
        refresh()
    }

    private fun markRead(which: (NoteEvent) -> Boolean) {
        val all = prefs.updateEvents { l -> l.map { if (!it.read && which(it)) it.copy(read = true, notified = true) else it } } ?: savedEvents()
        if (!historyCleared) events = all
        Notifier.clearRead(app, all)
    }

    fun markModuleRead(code: String) {
        val m = releve?.module(code) ?: return
        val seen = seenOnPage(savedEvents(), selected, m)
        if (seen.isNotEmpty()) markRead { it in seen }
    }

    fun markAllRead() = markRead { true }

    private var clearJob: Job? = null
    var historyCleared by mutableStateOf(false)
        private set

    fun clearHistory() {
        if (events.isEmpty()) return
        val gone = events.map { Triple(it.semId, it.key, it.ts) }.toSet()
        events = emptyList()
        historyCleared = true
        clearJob?.cancel()
        clearJob = viewModelScope.launch {
            kotlinx.coroutines.delay(5000)
            events = prefs.updateEvents { l -> l.filter { Triple(it.semId, it.key, it.ts) !in gone } } ?: savedEvents()
            historyCleared = false
            Notifier.clearRead(app, events)
        }
    }

    fun undoClearHistory() {
        clearJob?.cancel()
        clearJob = null
        historyCleared = false
        events = savedEvents()
    }

    fun openEvent(e: NoteEvent) {
        markRead { it.semId == e.semId && it.key == e.key }
        if (e.semId != selected) selectSemestre(e.semId)
        open(Route.ModuleDetail(e.moduleCode, e.key, isNew = !e.read))
    }

    private fun host(url: String) = try { Uri.parse(url).host } catch (_: Exception) { null }

    fun onPageLoaded(url: String) {
        if (host(url) == host(prefs.baseUrl) && !url.contains("doAuth") && !url.contains("ticket=")) checkLogin(false)
    }

    var webPageTrusted = false
    private var pendingCasHost: String? = null

    private val casOnly: Boolean get() = KnownSites.defaultCas(prefs.baseUrl) != null

    fun isTrustedLoginPage(url: String?, navigatedAway: Boolean): Boolean {
        if (url == null || !url.startsWith("https://", true) || !prefs.baseUrl.startsWith("https://", true)) return false
        val h = host(url)?.lowercase() ?: return false
        val base = host(prefs.baseUrl)?.lowercase()
        val cas = prefs.casHost
        return when {
            h == cas || h == base && !casOnly -> true
            cas == null && !navigatedAway && KnownSites.mayBeCas(prefs.baseUrl, h) -> { pendingCasHost = h; true }
            else -> false
        }
    }

    fun showLoginMessage(msg: String) {
        loginMessage = msg
    }

    fun captureOrigins(): Set<String> {
        val cas = prefs.casHost ?: return setOf("*")
        return setOfNotNull(host(prefs.baseUrl)?.lowercase().takeUnless { casOnly }, cas).map { "https://$it" }.toSet()
    }

    fun isCaptureOrigin(origin: String): Boolean {
        if (!origin.startsWith("https://", true)) return false
        val h = host(origin)?.lowercase() ?: return false
        return h == host(prefs.baseUrl)?.lowercase() && !casOnly || h == prefs.casHost || h == pendingCasHost
    }

    fun onCredentialsTyped(user: String, pass: String) {
        if (!webPageTrusted) return
        if (user.isNotBlank() && pass.isNotEmpty()) captured = Credentials(user.trim(), pass)
    }

    fun fillScript(submit: Boolean, host: String): String? {
        val c = creds.load() ?: return null
        return """
            (function(u,p,submit,H){
              if(location.protocol!=='https:'||location.hostname.toLowerCase()!==H) return 'host';
              var pw=document.querySelector('input[type=password]'); if(!pw) return 'nopw';
              if(pw.form){ try{ var a=new URL(pw.form.action||location.href, location.href);
                if(a.protocol!=='https:'||a.hostname.toLowerCase()!==H) return 'action'; }catch(x){ return 'action'; } }
              var f=pw.form||document;
              var us=f.querySelector('input[name=username],input#username,input[type=email],input[name=user],input[name=login],input[type=text]');
              if(!us) return 'nouser';
              function set(el,v){ var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');
                d.set.call(el,v); el.dispatchEvent(new Event('input',{bubbles:true})); el.dispatchEvent(new Event('change',{bubbles:true})); }
              set(us,u); set(pw,p);
              if(submit && pw.form){ var b=pw.form.querySelector('[type=submit]'); if(b){b.click();} else if(pw.form.requestSubmit){pw.form.requestSubmit();} else {pw.form.submit();} }
              return 'ok';
            })(${JSONObject.quote(c.user)},${JSONObject.quote(c.pass)},$submit,${JSONObject.quote(host.lowercase())});
        """.trimIndent()
    }

    fun checkLogin(manual: Boolean) {
        if (checkingLogin) return
        checkingLogin = true
        if (manual) loginMessage = "Vérification…"
        viewModelScope.launch {
            try {
                CookieManager.getInstance().flush()
                ScodocClient(app, prefs.baseUrl).semestres()
                if (prefs.casHost == null) pendingCasHost?.takeIf { it != host(prefs.baseUrl) }?.let { prefs.casHost = it }
                val c = captured
                captured = null
                prefs.casFails = 0
                entered(c?.user)
                if (c != null) offerToSave(c)
                refresh()
            } catch (e: NoReportException) {
                loginMessage = noReport(e)
            } catch (e: ServerDownException) {
                if (manual) loginMessage = serverDown(e)
            } catch (e: AuthRequiredException) {
                if (manual) loginMessage = "Pas encore connecté\u00A0: termine la connexion dans la page."
            } catch (e: Exception) {
                if (manual) loginMessage = "Impossible de lire les notes\u00A0: ${netMessage(e)}."
            } finally {
                checkingLogin = false
            }
        }
    }

    fun loginWithCredentials(user: String, pass: String) {
        val c = Credentials(user.trim(), pass)
        if (c.user.isEmpty() || c.pass.isEmpty()) {
            loginError = "Remplis l'identifiant et le mot de passe."
            return
        }
        login(c, saved = c == creds.load())
    }

    private fun login(c: Credentials, saved: Boolean) {
        if (loginBusy) return
        loginBusy = true
        loginError = null
        viewModelScope.launch {
            try {
                val client = ScodocClient(app, prefs.baseUrl, c, interactive = true)
                client.forgetSession()
                client.semestres()
                if (saved) creds.trust()
                entered(c.user)
                if (!saved) offerToSave(c)
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (saved && e is BadCredentialsException) prefs.credsRejected = true
                if (saved && e is LoginRetryException) prefs.casFails += 1
                savedRefused = prefs.credsRejected
                errorOnSaved = loginWithSavedBusy && !savedRefused
                loginError = if (saved && e is BadCredentialsException) "Ton mot de passe enregistré est refusé. S'il a changé, tape le nouveau." else loginProblem(e)
            } finally {
                loginBusy = false
                loginWithSavedBusy = false
            }
        }
    }

    private fun loginProblem(e: Exception): String = when (e) {
        is NoReportException -> noReport(e)
        is ServerDownException -> serverDown(e)
        is BadCredentialsException -> "Identifiant ou mot de passe incorrect."
        is LoginRetryException -> "Connexion non aboutie. Vérifie ton identifiant et ton mot de passe, puis réessaie."
        is AuthRequiredException -> "L'université demande une étape en plus. Utilise «\u00A0Se connecter via le site\u00A0» ci-dessous."
        else -> "Pas de connexion au serveur (${netMessage(e)})."
    }

    private fun serverDown(e: ServerDownException) =
        "${e.message}. Ton identifiant n'est pas en cause, réessaie plus tard."

    private fun noReport(e: NoReportException) = "${e.message}. Il faut un compte d'étudiant de l'IUT."

    fun loginWithSaved() {
        if (loginBusy) return
        val c = creds.load()
        if (c == null) {
            loginError = "Identifiants enregistrés illisibles, retape-les."
            errorOnSaved = false
            savedRefused = true
            return
        }
        loginWithSavedBusy = true
        login(c, saved = true)
    }

    private fun entered(user: String?) {
        if (prefs.loggedOut) {
            prefs.loggedOut = false
            reschedule()
        }
        ownedBy(user)
        sessionOk()
        loginMessage = null
        loginError = null
        webLogin = false
        screen = Screen.Main
        stack = emptyList()
    }

    private fun ownedBy(user: String?) {
        val known = prefs.account
        if (user == null || known == null || !known.equals(user, ignoreCase = true)) {
            hideNotes()
            forgetSites()
        }
        prefs.account = user
    }

    private fun hideNotes() {
        if (prefs.hasCachedNotes()) prefs.ownerUnsure = true
        userPickedSem = false
        semestres = emptyList()
        selected = null
        releve = null
        shownCheck = 0L
        simSaving?.cancel()
        sim = Simulated()
        repartitions.clear()
        events = emptyList()
        examLinks = emptyMap()
        prefs.openSem = null
    }

    private fun offerToSave(c: Credentials) {
        val old = creds.load()
        when {
            old == c -> creds.trust()
            old != null && old.user.equals(c.user, ignoreCase = true) -> {
                if (keep(c)) message = "Nouveau mot de passe enregistré"
            }
            else -> askSaveCreds = c
        }
    }

    fun dismissSaveCreds(save: Boolean) {
        val c = askSaveCreds ?: return
        askSaveCreds = null
        if (save) {
            if (keep(c)) message = "Identifiants enregistrés sur ce téléphone, chiffrés"
        } else if (hasCreds) {
            deleteCreds()
            message = null
        }
    }

    fun logout(keepUser: Boolean = false) {
        Session.end()
        loading = false
        prefs.loggedOut = true
        hideNotes()
        wipe(keepUser)
        synced = 0L
        mailNotif = false
        readCreds()
        savedRefused = false
        error = null
        sessionProblem = null
        captured = null
        askSaveCreds = null
        query = ""
        filter = "all"
        sort = SortMode.Code
        absFilter = 0
        stack = emptyList()
        tab = Tab.Home
        loginMessage = null
        loginError = null
        webLogin = false
        screen = Screen.Login
    }

    private fun wipe(keepUser: Boolean) {
        runCatching { NotesWorker.cancel(app) }
        runCatching { androidx.core.app.NotificationManagerCompat.from(app).cancelAll() }
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        runCatching { android.webkit.WebStorage.getInstance().deleteAllData() }
        prefs.wipePersonal(keepUser)
        fr.scodocprime.app.data.Crypto.forget(fr.scodocprime.app.data.Crypto.DATA)
        if (!keepUser) fr.scodocprime.app.data.Crypto.forget(fr.scodocprime.app.data.Crypto.CREDS)
        listOf("export", "docs", "WebView").forEach { runCatching { File(app.cacheDir, it).deleteRecursively() } }
    }

    private fun sessionOk() {
        sessionProblem = null
        savedRefused = prefs.credsRejected
        prefs.authExpiredNotified = false
        Notifier.clearAuth(app)
    }

    private fun keep(c: Credentials): Boolean {
        val ok = runCatching { creds.save(c) }.isSuccess
        if (!ok) message = "Enregistrement impossible, réessaie dans un moment"
        readCreds()
        savedRefused = prefs.credsRejected
        prefs.authExpiredNotified = false
        return ok
    }

    var credsChecking by mutableStateOf(false)
        private set
    var credsError by mutableStateOf<String?>(null)
    private var credsJob: Job? = null

    fun cancelCredsCheck() {
        credsJob?.cancel()
    }

    fun checkAndSave(user: String, pass: String, onSaved: () -> Unit) {
        if (credsChecking) return
        val c = Credentials(user.trim(), pass)
        val mine = Session.epoch
        val other = prefs.account?.equals(c.user, ignoreCase = true) == false
        credsChecking = true
        credsError = null
        credsJob = viewModelScope.launch {
            try {
                val doubt = try {
                    ScodocClient(app, prefs.baseUrl, c, interactive = true, jar = fr.scodocprime.app.data.MemoryJar()).semestres()
                    null
                } catch (e: BadCredentialsException) {
                    credsError = loginProblem(e)
                    return@launch
                } catch (e: LoginRetryException) {
                    credsError = loginProblem(e)
                    return@launch
                } catch (e: NoReportException) {
                    credsError = loginProblem(e)
                    return@launch
                } catch (e: AuthRequiredException) {
                    "l'université demande une étape en plus"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    netMessage(e)
                }
                if (mine != Session.epoch) return@launch
                if (!keep(c)) return@launch
                if (other) {
                    ScodocClient(app, prefs.baseUrl).forgetSession()
                    ownedBy(c.user)
                }
                message = if (doubt == null) "Identifiants vérifiés et enregistrés sur ce téléphone, chiffrés" else "Identifiants enregistrés, mais pas vérifiés\u00A0: $doubt"
                sessionProblem = null
                onSaved()
                refresh()
            } finally {
                credsChecking = false
            }
        }
    }

    fun deleteCreds() {
        creds.clear()
        readCreds()
        savedRefused = false
        if (mailNotif) toggleMailNotif(false)
        message = "Identifiants supprimés"
    }

    fun revealPassword(): String? = creds.load()?.pass

    fun toggleNotif(v: Boolean) {
        prefs.notifEnabled = v; notifEnabled = v
        reschedule()
    }

    private fun reschedule() {
        if (notifEnabled || mailNotif) NotesWorker.schedule(app, freq) else NotesWorker.cancel(app)
    }

    var mailNotif by mutableStateOf(prefs.mailNotif)
        private set
    var mailTesting by mutableStateOf(false)
        private set
    var mailProblem by mutableStateOf<MailResult?>(null)

    fun toggleMailNotif(v: Boolean) {
        if (mailTesting) return
        if (!v) {
            prefs.mailNotif = false; mailNotif = false
            reschedule()
            return
        }
        mailTesting = true
        val mine = Session.epoch
        viewModelScope.launch {
            try {
                prefs.mailCredsRejected = false
                val r = MailAccess.read(app, prefs, 20, mine)
                if (mine != Session.epoch) return@launch
                if (r is MailResult.Ok) {
                    prefs.mailLastSeen = maxOf(System.currentTimeMillis(), r.mails.maxOfOrNull { it.date } ?: 0L)
                    prefs.mailTroubleNotified = false
                    prefs.mailNotif = true; mailNotif = true
                    reschedule()
                    message = "Notifs de mails activées"
                } else {
                    mailProblem = r
                }
            } finally {
                mailTesting = false
            }
        }
    }

    fun setFrequency(m: Int) {
        prefs.freqMinutes = m; freq = m
        reschedule()
    }

    fun setQuiet(enabled: Boolean, start: Int = quietStart, end: Int = quietEnd) {
        prefs.quietEnabled = enabled; prefs.quietStart = start; prefs.quietEnd = end
        quietEnabled = enabled; quietStart = start; quietEnd = end
    }

    fun setAutoLoginEnabled(v: Boolean) {
        prefs.autoLogin = v; autoLogin = v
    }

    var notesOnLockScreen by mutableStateOf(prefs.notesOnLockScreen)
        private set

    fun changeNotesOnLockScreen(v: Boolean) {
        prefs.notesOnLockScreen = v; notesOnLockScreen = v
        if (!v) Notifier.clearDetails(app)
    }

    var devMode by mutableStateOf(prefs.devMode)
        private set

    fun changeDevMode(v: Boolean) {
        prefs.devMode = v; devMode = v
        message = if (v) "Mode développeur activé" else "Mode développeur désactivé"
    }

    var lockTries by mutableStateOf(prefs.lockTries)
        private set
    val canUnlockWithPassword: Boolean get() = creds.has() && lockTries < MAX_LOCK_TRIES

    fun unlockWithPassword(p: String): Boolean {
        if (!canUnlockWithPassword) return false
        val saved = creds.load()?.pass
        val ok = saved != null && java.security.MessageDigest.isEqual(saved.toByteArray(), p.toByteArray())
        lockTries = if (ok) 0 else lockTries + 1
        prefs.lockTries = lockTries
        return ok
    }

    fun wipeFromLock() {
        setLock(false)
        logout(keepUser = false)
        lockTries = 0
    }

    fun setLock(v: Boolean) {
        prefs.lockEnabled = v; lockEnabled = v
        if (v) Notifier.clearDetails(app)
    }

    fun setLockDelaySec(s: Int) {
        prefs.lockDelaySec = s; lockDelay = s
    }

    fun setThemeMode(t: Int) {
        prefs.theme = t; theme = t
    }

    fun equipTheme(id: String) {
        val t = Themes.byId(id)
        prefs.activeTheme = t.id
        activeTheme = t.id
    }

    fun setUrl(input: String) {
        var u = input.trim().ifEmpty { DEFAULT_URL }
        u = u.removePrefix("http://").removePrefix("https://")
        u = "https://$u"
        u = u.trimEnd('/').substringBefore("/services/").removeSuffix("/index.php").removeSuffix("/index.html")
        val parsed = runCatching { java.net.URI(u) }.getOrNull()
        if (parsed?.host.isNullOrEmpty() || parsed?.userInfo != null || parsed?.query != null || parsed?.fragment != null) {
            message = "Adresse ScoDoc invalide"
            return
        }
        if (u == prefs.baseUrl || urlChecking) return
        urlChecking = true
        viewModelScope.launch {
            try {
                ScodocClient(app, u, jar = fr.scodocprime.app.data.MemoryJar()).ping()
                moveTo(u)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Adresse refusée, rien n'a changé\u00A0: ${netMessage(e)}"
            } finally {
                urlChecking = false
            }
        }
    }

    var urlChecking by mutableStateOf(false)
        private set

    fun backToIut() = moveTo(DEFAULT_URL)

    private fun moveTo(u: String) {
        val otherHost = host(u)?.lowercase() != host(prefs.baseUrl)?.lowercase()
        if (otherHost) {
            prefs.casHost = null
            prefs.extraCasHosts = emptySet()
        }
        prefs.baseUrl = u
        baseUrl = u
        if (!otherHost) {
            hideNotes()
            refresh()
            return
        }
        logout(keepUser = false)
        creds.clear()
        readCreds()
        loginMessage = "Nouvelle adresse\u00A0: tes identifiants enregistrés sont effacés. Connecte-toi."
    }

    var checkingNow by mutableStateOf(false)
        private set

    fun checkNow() {
        if (checkingNow) return
        checkingNow = true
        val known = savedEvents().map { it.key to it.value }.toSet()
        viewModelScope.launch {
            val check = try {
                NotesWorker.runNow(app)
            } finally {
                checkingNow = false
            }
            if (prefs.loggedOut) return@launch
            syncCache()
            sessionLost(check.why)
            val notes = savedEvents().count { (it.key to it.value) !in known }
            message = checkMessage(check, notes)
        }
    }

    var updateChecking by mutableStateOf(false)
        private set
    var updateStep by mutableStateOf<UpdateStep?>(null)
        private set
    var updateCard by mutableStateOf(cardFromPrefs())
        private set
    private var updateJob: Job? = null

    private fun cardFromPrefs(): AppUpdate? =
        prefs.pendingUpdate?.takeIf { Updates.isNewer(it.version, BuildConfig.VERSION_NAME) && System.currentTimeMillis() >= prefs.updateSnoozedUntil }

    private suspend fun searchUpdate(): AppUpdate? {
        val found = withContext(Dispatchers.IO) { Updates.check(BuildConfig.VERSION_NAME) }
        if (found?.version != prefs.pendingUpdate?.version) prefs.updateSnoozedUntil = 0L
        prefs.pendingUpdate = found
        prefs.updateCheckedAt = System.currentTimeMillis()
        updateCard = cardFromPrefs()
        return found
    }

    fun checkUpdateDaily() {
        updateCard = cardFromPrefs()
        val age = System.currentTimeMillis() - prefs.updateCheckedAt
        if (updateChecking || age in 0 until UPDATE_EVERY_MS) return
        updateChecking = true
        viewModelScope.launch {
            try {
                searchUpdate()
            } catch (_: Exception) {
            } finally {
                updateChecking = false
            }
        }
    }

    fun checkUpdate() {
        if (updateChecking) return
        updateChecking = true
        viewModelScope.launch {
            try {
                val found = searchUpdate()
                if (found == null) message = "Blagnion est à jour" else updateStep = UpdateStep.Ask(found)
            } catch (e: Exception) {
                message = "Recherche impossible\u00A0: ${netMessage(e)}"
            } finally {
                updateChecking = false
            }
        }
    }

    fun snoozeUpdate() {
        prefs.updateSnoozedUntil = System.currentTimeMillis() + UPDATE_SNOOZE_MS
        updateCard = null
    }

    fun startUpdate(u: AppUpdate) {
        if (!AppInstaller.allowed(app)) {
            updateStep = UpdateStep.Permission(u)
            return
        }
        updateJob?.cancel()
        updateStep = UpdateStep.Downloading(u, 0f)
        updateJob = viewModelScope.launch {
            try {
                val file = AppInstaller.download(app, u) { p ->
                    viewModelScope.launch { if (updateStep is UpdateStep.Downloading) updateStep = UpdateStep.Downloading(u, p) }
                }
                updateStep = UpdateStep.Installing(u)
                AppInstaller.install(app, file)
                updateStep = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: InstallCancelled) {
                updateStep = null
            } catch (e: Exception) {
                updateStep = UpdateStep.Failed(u, netMessage(e).replaceFirstChar { it.uppercase() })
            }
        }
    }

    fun closeUpdate() {
        updateJob?.cancel()
        updateJob = null
        updateStep = null
    }

    suspend fun exportFile(): File = withContext(Dispatchers.IO) {
        val o = JSONObject()
        o.put("url", prefs.baseUrl)
        o.put("exportedAt", System.currentTimeMillis())
        prefs.cachedSemestres()?.let { o.put("semestresEtudiant", it) }
        selected?.let { s -> prefs.cachedReleve(s)?.let { o.put("relevéEtudiant", JSONObject(it)) } }
        val dir = File(app.cacheDir, "export").apply { mkdirs() }
        File(dir, "scodoc-donnees.json").apply { writeText(o.toString(2)) }
    }
}

fun checkMessage(c: NotesWorker.Check, notes: Int): String {
    fun many(n: Int, one: String, more: String) = if (n == 0) null else if (n == 1) "1 $one" else "$n $more"
    return when (c.why) {
        Why.Offline -> "Vérification impossible\u00A0: pas d'accès à internet"
        Why.Session -> "Vérification impossible\u00A0: ta session a expiré, reconnecte-toi depuis l'accueil"
        Why.Password -> "Vérification impossible\u00A0: ton mot de passe enregistré est refusé"
        Why.Step -> "Vérification impossible\u00A0: l'université demande une étape de connexion en plus"
        Why.Down -> "Vérification impossible\u00A0: ScoDoc ne répond pas, réessaie plus tard"
        Why.Ok -> listOfNotNull(many(notes, "nouvelle note", "nouvelles notes"), many(c.mails ?: 0, "nouveau mail", "nouveaux mails"))
            .joinToString(" et ").ifEmpty { "rien de nouveau" }
            .let { if (c.mails == null) "Notes vérifiées, $it. La messagerie n'a pas répondu." else "Vérification faite, $it" }
    }
}

const val MAX_LOCK_TRIES = 5

sealed interface Repart {
    data object Loading : Repart
    data object TooFew : Repart
    data object Session : Repart
    data class Data(val bins: List<Int>) : Repart
    data object Error : Repart
}
