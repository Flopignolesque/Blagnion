package fr.scodocprime.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.scodocprime.app.data.Bet
import fr.scodocprime.app.data.GroupDetail
import fr.scodocprime.app.data.Leaderboard
import fr.scodocprime.app.data.Me
import fr.scodocprime.app.data.OnlineClient
import fr.scodocprime.app.data.OnlineError
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.data.RouletteResult
import fr.scodocprime.app.data.SoloGame
import fr.scodocprime.app.data.TableView
import fr.scodocprime.app.data.Trade
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** État du mode en ligne : Scoins, paris, casino, classement, échanges, boutique. */
class OnlineViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    val client = OnlineClient(prefs)

    val enabled get() = client.enabled
    var registered by mutableStateOf(client.registered)
        private set
    var me by mutableStateOf<Me?>(client.cachedMe())
        private set
    var busy by mutableStateOf(false)
        private set
    /** Message ponctuel (erreur ou confirmation) affiché en bas de l'écran. */
    var toast by mutableStateOf<String?>(null)
    /** "+10 🪙" qui s'affiche quand la récompense quotidienne tombe. */
    var coinPop by mutableStateOf<Int?>(null)

    var subTab by mutableStateOf(0)
    var group by mutableStateOf<GroupDetail?>(null)
        private set
    var currentBet by mutableStateOf<Bet?>(null)
        private set
    var leaderboard by mutableStateOf<Leaderboard?>(null)
        private set
    var trades by mutableStateOf<List<Trade>>(emptyList())
        private set
    var roulette by mutableStateOf<RouletteResult?>(null)
        private set
    var solo by mutableStateOf<SoloGame?>(null)
        private set
    var table by mutableStateOf<TableView?>(null)
        private set
    private var tablePoll: Job? = null

    val balance: Int get() = me?.balance ?: 0
    val selectedGroupId: Long? get() = me?.groups?.let { gs -> gs.firstOrNull { it.id == prefs.selectedGroup }?.id ?: gs.firstOrNull()?.id }

    init {
        if (registered && enabled) {
            refreshMe()
            claimDaily()
        }
    }

    private fun run(onOk: (suspend () -> Unit)? = null, onError: (() -> Unit)? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try {
                block()
                onOk?.invoke()
            } catch (e: OnlineError) {
                onError?.invoke()
                if (e.status == 401) {
                    toast = "Compte introuvable sur le serveur. Reconnecte-toi avec ton code de récupération."
                } else {
                    toast = e.message
                }
            } catch (e: Exception) {
                onError?.invoke()
                toast = "Pas de connexion au serveur des paris"
            } finally {
                busy = false
            }
        }
    }

    // ---------------- Compte ----------------

    fun register(pseudo: String, allowBets: Boolean) = run {
        me = client.register(pseudo.trim(), allowBets)
        registered = true
        fr.scodocprime.app.work.NotesWorker.schedule(getApplication<Application>(), prefs.freqMinutes)
        claimDaily()
    }

    fun recover(code: String) = run {
        me = client.recover(code)
        registered = true
        toast = "Compte retrouvé : ${me?.pseudo}"
    }

    fun logout() {
        client.logout()
        registered = false
        me = null
        group = null
    }

    fun refreshMe() = run { me = client.me() }

    /** Au retour au premier plan : réclame les +10 si un nouveau jour a commencé. */
    fun onResume() {
        val m = me ?: return
        if (registered && enabled && (m.dailyAvailable || System.currentTimeMillis() >= m.nextDailyAt)) claimDaily()
    }

    fun claimDaily() = run {
        val got = client.daily()
        me = client.me()
        if (got > 0) coinPop = got
    }

    fun updateProfile(pseudo: String? = null, allowBets: Boolean? = null) = run {
        me = client.updateMe(pseudo, allowBets)
        toast = "Profil mis à jour"
    }

    // ---------------- Groupes et paris ----------------

    fun selectGroup(id: Long) {
        prefs.selectedGroup = id
        loadGroup()
    }

    fun loadGroup() {
        val id = selectedGroupId ?: return
        run { group = client.group(id) }
    }

    fun createGroup(name: String) = run {
        val g = client.createGroup(name)
        me = client.me()
        prefs.selectedGroup = g.optLong("id")
        group = client.group(g.optLong("id"))
        toast = "Groupe créé ! Code à partager : ${g.optString("code")}"
    }

    fun joinGroup(code: String) = run {
        val g = client.joinGroup(code.trim().uppercase())
        me = client.me()
        prefs.selectedGroup = g.optLong("id")
        group = client.group(g.optLong("id"))
        toast = "Bienvenue dans « ${g.optString("name")} »"
    }

    fun leaveGroup(id: Long) = run {
        client.leaveGroup(id)
        me = client.me()
        group = null
        selectedGroupId?.let { group = client.group(it) }
    }

    fun openBet(id: Long) {
        currentBet = group?.bets?.firstOrNull { it.id == id }
        run { currentBet = client.bet(id) }
    }

    fun createBet(body: JSONObject, onDone: () -> Unit) = run(onOk = { onDone() }) {
        client.createBet(body)
        me = client.me()
        group = selectedGroupId?.let { client.group(it) }
        toast = "Pari créé"
    }

    fun wager(bet: Bet, prediction: String, stake: Int) = run {
        currentBet = client.wager(bet.id, prediction, stake)
        me = client.me()
        toast = "Mise placée : $stake 🪙"
    }

    fun resolveLibre(bet: Bet, choice: Int) = run {
        client.resolve(bet.id, choice)
        currentBet = client.bet(bet.id)
        me = client.me()
    }

    fun cancelBet(bet: Bet, onDone: () -> Unit) = run(onOk = { onDone() }) {
        client.cancelBet(bet.id)
        group = selectedGroupId?.let { client.group(it) }
        me = client.me()
        toast = "Pari annulé, les joueurs sont remboursés"
    }

    // ---------------- Casino ----------------

    fun spin(bets: JSONArray, onFail: () -> Unit = {}, onResult: (RouletteResult) -> Unit) = run(onError = onFail) {
        val r = client.roulette(bets)
        roulette = r
        me = me?.copy(balance = r.balance)
        onResult(r)
    }

    fun soloLoad() = run {
        val (g, b) = client.soloCurrent()
        solo = g
        me = me?.copy(balance = b)
    }

    fun soloStart(bet: Int) = run {
        val (g, b) = client.soloStart(bet)
        solo = g
        me = me?.copy(balance = b)
    }

    fun soloAction(a: String) = run {
        val (g, b) = client.soloAction(a)
        solo = g
        me = me?.copy(balance = b)
    }

    fun soloReset() {
        solo = null
    }

    fun openTable(onOpen: (Long) -> Unit) {
        val gid = selectedGroupId ?: return
        run {
            val t = client.openTable(gid)
            table = t
            onOpen(t.id)
        }
    }

    fun tableAction(action: String, amount: Int? = null) {
        val id = table?.id ?: return
        run {
            table = client.tableAction(id, action, amount)
            if (action in setOf("bet", "double", "leave", "next", "deal")) me = client.me()
        }
    }

    /** Rafraîchit la table toutes les 2 s tant que l'écran est ouvert. */
    fun watchTable(id: Long) {
        tablePoll?.cancel()
        tablePoll = viewModelScope.launch {
            var lastPhase: String? = null
            while (isActive) {
                try {
                    val t = client.table(id)
                    table = t
                    if (t.phase == "done" && lastPhase != "done") me = client.me()
                    lastPhase = t.phase
                } catch (_: Exception) {
                }
                delay(2000)
            }
        }
    }

    fun stopWatchingTable() {
        tablePoll?.cancel()
        tablePoll = null
    }

    // ---------------- Amis ----------------

    var friends by mutableStateOf<fr.scodocprime.app.data.Friends?>(null)
        private set
    var friendProfile by mutableStateOf<fr.scodocprime.app.data.FriendProfile?>(null)

    fun loadFriends() = run { friends = client.friends() }

    fun addFriend(pseudo: String) = run {
        client.friendRequest(pseudo.trim())
        friends = client.friends()
        toast = "Demande envoyée à ${pseudo.trim()}"
    }

    fun acceptFriend(id: Long) = run {
        client.friendAccept(id)
        friends = client.friends()
    }

    fun removeFriend(id: Long) = run {
        client.friendRemove(id)
        friends = client.friends()
        friendProfile = null
    }

    fun openFriend(id: Long) = run { friendProfile = client.friendProfile(id) }

    /** Résumé de collection visible par les amis : compteurs + thème équipé (jamais le contenu 18+). */
    fun syncProfile(mainVm: MainViewModel) {
        if (!registered || !enabled) return
        val owned = mainVm.owned
        val gachaGot = Themes.gacha.count { (owned[it.id] ?: 0) > 0 }
        val shopGot = Themes.shop.count { !it.nsfw && it.id in mainVm.shopOwned }
        val total = Themes.gacha.size + Themes.shop.count { !it.nsfw }
        val secrets = Themes.gacha.count { it.rarity == Rarity.SECRET && (owned[it.id] ?: 0) > 0 }
        val eq = Themes.byId(mainVm.activeTheme).let { if (it.nsfw) Themes.byId("auto") else it }
        viewModelScope.launch { runCatching { client.setProfile(gachaGot + shopGot, total, secrets, eq.name, eq.emoji) } }
    }

    // ---------------- Classement, échanges, boutique ----------------

    fun loadLeaderboard() = run { leaderboard = client.leaderboard() }

    fun loadTrades() = run { trades = client.trades() }

    fun proposeTrade(to: String, giveCoins: Int, giveThemes: List<String>, wantCoins: Int, wantThemes: List<String>, onDone: () -> Unit) =
        run(onOk = { onDone() }) {
            client.proposeTrade(to, giveCoins, giveThemes, wantCoins, wantThemes)
            trades = client.trades()
            toast = "Proposition envoyée à $to"
        }

    fun tradeAction(t: Trade, action: String) = run {
        client.tradeAction(t.id, action)
        trades = client.trades()
        me = client.me()
        toast = when (action) {
            "accept" -> "Échange effectué"
            "decline" -> "Échange refusé"
            else -> "Proposition annulée"
        }
    }

    fun buy(themeId: String, name: String, onDone: () -> Unit) = run(onOk = { onDone() }) {
        me = client.buy(themeId)
        toast = "« $name » ajouté à ta collection"
    }

    override fun onCleared() {
        stopWatchingTable()
        super.onCleared()
    }
}
