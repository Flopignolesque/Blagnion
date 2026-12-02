package fr.scodocprime.app.data

import fr.scodocprime.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

// =====================================================================
// Modèles (mode en ligne : Scoins, paris, casino, boutique, échanges)
// =====================================================================

data class GroupRef(val id: Long, val name: String, val code: String)

data class Me(
    val id: Long,
    val pseudo: String,
    val allowBets: Boolean,
    val balance: Int,
    val dailyAvailable: Boolean,
    val nextDailyAt: Long,
    val createRemaining: Int,
    val createNextRefillAt: Long?,
    val shop: Set<String>,
    val groups: List<GroupRef>,
    val serverNow: Long,
)

data class Member(val id: Long, val pseudo: String, val allowBets: Boolean)

data class MyWager(val prediction: String, val stake: Int, val odds: Double, val payout: Int?)
data class PubWager(val pseudo: String, val prediction: String, val stake: Int, val odds: Double, val payout: Int?)

data class Bet(
    val id: Long,
    val groupId: Long,
    val kind: String,
    val question: String,
    val evalId: String?,
    val moduleCode: String?,
    val stat: String?,
    val targetId: Long?,
    val targetPseudo: String?,
    val tolerance: Double?,
    val choices: List<String>?,
    val status: String,
    val result: String?,
    val closesAt: Long,
    val creatorId: Long,
    val creatorPseudo: String,
    val wagerCount: Int,
    val totalStake: Int,
    /** Un résultat a déjà été envoyé (stat de promo en attente de confirmation) : plus de mises. */
    val reported: Boolean = false,
    val mine: MyWager?,
    val wagers: List<PubWager>?,
) {
    val isOpen get() = status == "open"
}

data class TableRef(val id: Long, val hostId: Long, val phase: String, val players: List<String>)

data class GroupDetail(
    val id: Long,
    val name: String,
    val code: String,
    val members: List<Member>,
    val bets: List<Bet>,
    val tables: List<TableRef>,
)

data class LeaderRow(val rank: Int, val pseudo: String, val balance: Int)
data class Leaderboard(val day: String?, val rows: List<LeaderRow>, val myRank: Int?, val myBalance: Int?)

data class Trade(
    val id: Long,
    val incoming: Boolean,
    val from: String,
    val to: String,
    val giveCoins: Int,
    val giveThemes: List<String>,
    val wantCoins: Int,
    val wantThemes: List<String>,
    val status: String,
)

data class SoloGame(
    val status: String,
    val bet: Int,
    val doubled: Boolean,
    val player: List<String>,
    val playerValue: Int,
    val dealer: List<String>,
    val dealerValue: Int?,
    val canDouble: Boolean,
    val outcome: String?,
    val payout: Int?,
)

data class Seat(
    val userId: Long,
    val pseudo: String,
    val bet: Int,
    val doubled: Boolean,
    val cards: List<String>,
    val value: Int?,
    val status: String,
    val outcome: String?,
    val payout: Int?,
)

data class TableView(
    val id: Long,
    val hostId: Long,
    val status: String,
    val phase: String,
    val turnUserId: Long?,
    val turnDeadline: Long?,
    val dealer: List<String>,
    val dealerValue: Int?,
    val seats: List<Seat>,
    val me: Long,
    val serverNow: Long,
)

data class FriendProfile(
    val id: Long,
    val pseudo: String,
    val balance: Int,
    val lastSeen: Long?,
    val themes: Int,
    val themesTotal: Int,
    val secrets: Int,
    val equipped: String?,
    val equippedEmoji: String?,
    val bets: Int = 0,
    val wins: Int = 0,
    val net: Int = 0,
)

data class FriendRef(val id: Long, val pseudo: String)

data class Friends(
    val friends: List<FriendProfile>,
    val incoming: List<FriendRef>,
    val outgoing: List<FriendRef>,
    val board: List<LeaderRow>,
)

data class RouletteResult(val number: Int, val color: String, val stake: Int, val payout: Int, val balance: Int)

data class OnlineEvent(val id: Long, val type: String, val payload: JSONObject)

class OnlineError(val status: Int, message: String, val extra: JSONObject? = null) : Exception(message)

private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k)
private fun JSONObject.longOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)
private fun JSONObject.intOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else optInt(k)
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
private inline fun <T> JSONArray?.objs(f: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

object OnlineParse {
    fun me(o: JSONObject): Me {
        val c = o.optJSONObject("create") ?: JSONObject()
        return Me(
            id = o.optLong("id"),
            pseudo = o.optString("pseudo"),
            allowBets = o.optBoolean("allowBets", true),
            balance = o.optInt("balance"),
            dailyAvailable = o.optBoolean("dailyAvailable"),
            nextDailyAt = o.optLong("nextDailyAt"),
            createRemaining = c.optInt("remaining", 0),
            createNextRefillAt = c.longOrNull("nextRefillAt"),
            shop = o.optJSONArray("shop").strings().toSet(),
            groups = o.optJSONArray("groups").objs { GroupRef(it.optLong("id"), it.optString("name"), it.optString("code")) },
            serverNow = o.optLong("now", System.currentTimeMillis()),
        )
    }

    fun bet(o: JSONObject): Bet {
        val mine = o.optJSONObject("mine")
        return Bet(
            id = o.optLong("id"),
            groupId = o.optLong("groupId"),
            kind = o.optString("kind"),
            question = o.optString("question"),
            evalId = o.str("evalId"),
            moduleCode = o.str("moduleCode"),
            stat = o.str("stat"),
            targetId = o.longOrNull("targetId"),
            targetPseudo = o.str("targetPseudo"),
            tolerance = if (o.isNull("tolerance")) null else o.optDouble("tolerance"),
            choices = if (o.isNull("choices")) null else o.optJSONArray("choices").strings(),
            status = o.optString("status"),
            result = o.str("result"),
            closesAt = o.optLong("closesAt"),
            creatorId = o.optLong("creatorId"),
            creatorPseudo = o.optString("creatorPseudo"),
            wagerCount = o.optInt("wagerCount"),
            reported = o.optBoolean("reported"),
            totalStake = o.optInt("totalStake"),
            mine = mine?.let { MyWager(it.optString("prediction"), it.optInt("stake"), it.optDouble("odds"), it.intOrNull("payout")) },
            wagers = if (o.isNull("wagers")) null else o.optJSONArray("wagers").objs {
                PubWager(it.optString("pseudo"), it.optString("prediction"), it.optInt("stake"), it.optDouble("odds"), it.intOrNull("payout"))
            },
        )
    }

    fun group(o: JSONObject) = GroupDetail(
        id = o.optLong("id"),
        name = o.optString("name"),
        code = o.optString("code"),
        members = o.optJSONArray("members").objs { Member(it.optLong("id"), it.optString("pseudo"), it.optBoolean("allowBets")) },
        bets = o.optJSONArray("bets").objs { bet(it) },
        tables = o.optJSONArray("tables").objs { TableRef(it.optLong("id"), it.optLong("hostId"), it.optString("phase"), it.optJSONArray("players").strings()) },
    )

    fun friend(o: JSONObject): FriendProfile {
        val pr = o.optJSONObject("profile") ?: JSONObject()
        val st = o.optJSONObject("stats") ?: JSONObject()
        return FriendProfile(
            id = o.optLong("id"), pseudo = o.optString("pseudo"), balance = o.optInt("balance"),
            lastSeen = o.longOrNull("lastSeen"),
            themes = pr.optInt("themes"), themesTotal = pr.optInt("themesTotal"), secrets = pr.optInt("secrets"),
            equipped = pr.str("equipped"), equippedEmoji = pr.str("equippedEmoji"),
            bets = st.optInt("bets"), wins = st.optInt("wins"), net = st.optInt("net"),
        )
    }

    fun friends(o: JSONObject) = Friends(
        friends = o.optJSONArray("friends").objs { friend(it) },
        incoming = o.optJSONArray("incoming").objs { FriendRef(it.optLong("id"), it.optString("pseudo")) },
        outgoing = o.optJSONArray("outgoing").objs { FriendRef(it.optLong("id"), it.optString("pseudo")) },
        board = o.optJSONArray("board").objs { LeaderRow(it.optInt("rank"), it.optString("pseudo"), it.optInt("balance")) },
    )

    fun solo(o: JSONObject?): SoloGame? = o?.let {
        SoloGame(
            status = it.optString("status"),
            bet = it.optInt("bet"),
            doubled = it.optBoolean("doubled"),
            player = it.optJSONArray("player").strings(),
            playerValue = it.optInt("playerValue"),
            dealer = it.optJSONArray("dealer").strings(),
            dealerValue = it.intOrNull("dealerValue"),
            canDouble = it.optBoolean("canDouble"),
            outcome = it.str("outcome"),
            payout = it.intOrNull("payout"),
        )
    }

    fun table(o: JSONObject) = TableView(
        id = o.optLong("id"),
        hostId = o.optLong("hostId"),
        status = o.optString("status"),
        phase = o.optString("phase"),
        turnUserId = o.longOrNull("turnUserId"),
        turnDeadline = o.longOrNull("turnDeadline"),
        dealer = o.optJSONArray("dealer").strings(),
        dealerValue = o.intOrNull("dealerValue"),
        seats = o.optJSONArray("seats").objs {
            Seat(
                it.optLong("userId"), it.optString("pseudo"), it.optInt("bet"), it.optBoolean("doubled"),
                it.optJSONArray("cards").strings(), it.intOrNull("value"), it.optString("status"),
                it.str("outcome"), it.intOrNull("payout"),
            )
        },
        me = o.optLong("me"),
        serverNow = o.optLong("now", System.currentTimeMillis()),
    )
}

// =====================================================================
// Cotes : même formule que le serveur (affichage en direct avant de miser)
// =====================================================================

object Odds {
    private const val RTP = 1.05
    private const val MIN = 1.10
    private const val MAX = 25.0

    private fun erf(x0: Double): Double {
        val s = if (x0 < 0) -1.0 else 1.0
        val x = abs(x0)
        val t = 1 / (1 + 0.3275911 * x)
        val y = 1 - ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return s * y
    }

    private fun phi(z: Double) = 0.5 * (1 + erf(z / sqrt(2.0)))

    private fun dist(kind: String, stat: String?): Pair<Double, Double> = when {
        kind == "note" -> 11.5 to 3.5
        stat == "min" -> 4.0 to 3.0
        stat == "max" -> 17.5 to 2.0
        else -> 11.0 to 2.5
    }

    fun forPrediction(kind: String, stat: String?, prediction: Double, tolerance: Double): Double {
        val (mu, sigma) = dist(kind, stat)
        val lo = maxOf(0.0, prediction - tolerance)
        val hi = minOf(20.0, prediction + tolerance)
        if (hi <= lo) return MAX
        val norm = phi((20 - mu) / sigma) - phi((0 - mu) / sigma)
        val p = (phi((hi - mu) / sigma) - phi((lo - mu) / sigma)) / norm
        val o = if (p <= 0) MAX else RTP / p
        return Math.round(o.coerceIn(MIN, MAX) * 100) / 100.0
    }

    fun forChoices(n: Int): Double = Math.round((RTP * n).coerceIn(MIN, MAX) * 100) / 100.0

    fun payout(stake: Int, odds: Double): Int = floor(stake * odds).toInt()
}

// =====================================================================
// Client HTTP
// =====================================================================

class OnlineClient(private val prefs: Prefs) {
    val enabled: Boolean get() = BuildConfig.PARIS_URL.isNotBlank()
    val registered: Boolean get() = prefs.onlineToken != null

    private fun token(): String? = prefs.onlineToken?.let { Crypto.decrypt(it) }

    /** Code de récupération (= jeton) à garder pour retrouver son compte. */
    fun recoveryCode(): String? = token()

    fun logout() {
        prefs.onlineToken = null
        prefs.onlineMeCache = null
    }

    private suspend fun call(method: String, path: String, body: JSONObject? = null, useToken: String? = token()): Any =
        withContext(Dispatchers.IO) {
            if (!enabled) throw OnlineError(0, "Le serveur des paris n'est pas encore configuré")
            val c = URL(BuildConfig.PARIS_URL + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.setRequestProperty("Accept", "application/json")
                if (useToken != null) c.setRequestProperty("Authorization", "Bearer $useToken")
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = c.responseCode
                val text = (if (code >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: ""
                val parsed: Any = try {
                    if (text.trim().startsWith("[")) JSONArray(text) else JSONObject(text)
                } catch (e: Exception) {
                    throw IOException("Réponse invalide du serveur ($code)")
                }
                if (code >= 400) {
                    val o = parsed as? JSONObject
                    throw OnlineError(code, o?.optString("error")?.ifBlank { null } ?: "Erreur $code", o)
                }
                parsed
            } finally {
                c.disconnect()
            }
        }

    private suspend fun obj(method: String, path: String, body: JSONObject? = null) = call(method, path, body) as JSONObject

    // ----- Compte -----

    suspend fun register(pseudo: String, allowBets: Boolean): Me {
        val r = call("POST", "/register", JSONObject().put("pseudo", pseudo).put("allowBets", allowBets), useToken = null) as JSONObject
        prefs.onlineToken = Crypto.encrypt(r.getString("token"))
        return cacheMe(r.getJSONObject("me"))
    }

    suspend fun recover(code: String): Me {
        val t = code.trim().lowercase()
        val r = call("GET", "/me", useToken = t) as JSONObject
        prefs.onlineToken = Crypto.encrypt(t)
        return cacheMe(r)
    }

    private fun cacheMe(o: JSONObject): Me {
        prefs.onlineMeCache = o.toString()
        val me = OnlineParse.me(o)
        prefs.shopOwned = me.shop
        return me
    }

    fun cachedMe(): Me? = prefs.onlineMeCache?.let { runCatching { OnlineParse.me(JSONObject(it)) }.getOrNull() }

    suspend fun me(): Me = cacheMe(obj("GET", "/me"))

    suspend fun updateMe(pseudo: String? = null, allowBets: Boolean? = null): Me {
        val b = JSONObject()
        pseudo?.let { b.put("pseudo", it) }
        allowBets?.let { b.put("allowBets", it) }
        return cacheMe(obj("POST", "/me", b))
    }

    /** @return le nombre de pièces gagnées (0 si déjà récupéré aujourd'hui). */
    suspend fun daily(): Int = obj("POST", "/daily").optInt("amount")

    // ----- Groupes et paris -----

    suspend fun createGroup(name: String) = obj("POST", "/groups", JSONObject().put("name", name))
    suspend fun joinGroup(code: String) = obj("POST", "/groups/join", JSONObject().put("code", code))
    suspend fun leaveGroup(id: Long) = obj("POST", "/groups/$id/leave")
    suspend fun group(id: Long): GroupDetail = OnlineParse.group(obj("GET", "/groups/$id"))
    suspend fun bet(id: Long): Bet = OnlineParse.bet(obj("GET", "/bets/$id"))
    suspend fun createBet(b: JSONObject): Bet = OnlineParse.bet(obj("POST", "/bets", b).getJSONObject("bet"))
    suspend fun wager(id: Long, prediction: String, stake: Int): Bet =
        OnlineParse.bet(obj("POST", "/bets/$id/wager", JSONObject().put("prediction", prediction).put("stake", stake)).getJSONObject("bet"))
    suspend fun resolve(id: Long, choice: Int) = obj("POST", "/bets/$id/resolve", JSONObject().put("choice", choice))
    suspend fun cancelBet(id: Long) = obj("POST", "/bets/$id/cancel")
    suspend fun report(id: Long, value: Double) = obj("POST", "/bets/$id/report", JSONObject().put("value", value))
    suspend fun pending(): JSONArray = obj("GET", "/me/pending").optJSONArray("reports") ?: JSONArray()
    suspend fun events(since: Long): List<OnlineEvent> =
        obj("GET", "/me/events?since=$since").optJSONArray("events").objs { OnlineEvent(it.optLong("id"), it.optString("type"), it.optJSONObject("payload") ?: JSONObject()) }

    // ----- Casino -----

    suspend fun roulette(bets: JSONArray): RouletteResult {
        val o = obj("POST", "/roulette/spin", JSONObject().put("bets", bets))
        return RouletteResult(o.optInt("number"), o.optString("color"), o.optInt("stake"), o.optInt("payout"), o.optInt("balance"))
    }

    suspend fun soloCurrent(): Pair<SoloGame?, Int> = obj("GET", "/bj/solo").let { OnlineParse.solo(it.optJSONObject("game")) to it.optInt("balance") }
    suspend fun soloStart(bet: Int) = obj("POST", "/bj/solo/start", JSONObject().put("bet", bet)).let { OnlineParse.solo(it.optJSONObject("game")) to it.optInt("balance") }
    suspend fun soloAction(a: String) = obj("POST", "/bj/solo/$a").let { OnlineParse.solo(it.optJSONObject("game")) to it.optInt("balance") }
    suspend fun openTable(groupId: Long) = OnlineParse.table(obj("POST", "/bj/tables", JSONObject().put("groupId", groupId)))
    suspend fun table(id: Long) = OnlineParse.table(obj("GET", "/bj/tables/$id"))
    suspend fun tableAction(id: Long, action: String, amount: Int? = null) =
        OnlineParse.table(obj("POST", "/bj/tables/$id/$action", amount?.let { JSONObject().put("amount", it) }))

    // ----- Amis -----

    suspend fun friends(): Friends = OnlineParse.friends(obj("GET", "/friends"))
    suspend fun friendRequest(pseudo: String) = obj("POST", "/friends/request", JSONObject().put("pseudo", pseudo))
    suspend fun friendAccept(id: Long) = obj("POST", "/friends/$id/accept")
    suspend fun friendRemove(id: Long) = obj("POST", "/friends/$id/remove")
    suspend fun friendProfile(id: Long): FriendProfile = OnlineParse.friend(obj("GET", "/friends/$id"))
    suspend fun setProfile(themes: Int, themesTotal: Int, secrets: Int, equipped: String, emoji: String) = obj(
        "POST", "/me/profile",
        JSONObject().put("themes", themes).put("themesTotal", themesTotal).put("secrets", secrets).put("equipped", equipped).put("equippedEmoji", emoji),
    )

    // ----- Boutique, échanges, classement -----

    suspend fun buy(themeId: String): Me = cacheMe(obj("POST", "/shop/buy", JSONObject().put("themeId", themeId)))

    suspend fun trades(): List<Trade> = obj("GET", "/trades").optJSONArray("trades").objs {
        Trade(
            it.optLong("id"), it.optBoolean("incoming"), it.optString("from"), it.optString("to"),
            it.optInt("giveCoins"), it.optJSONArray("giveThemes").strings(), it.optInt("wantCoins"),
            it.optJSONArray("wantThemes").strings(), it.optString("status"),
        )
    }

    suspend fun proposeTrade(to: String, giveCoins: Int, giveThemes: List<String>, wantCoins: Int, wantThemes: List<String>) =
        obj(
            "POST", "/trades",
            JSONObject().put("to", to).put("giveCoins", giveCoins).put("giveThemes", JSONArray(giveThemes))
                .put("wantCoins", wantCoins).put("wantThemes", JSONArray(wantThemes)),
        )

    suspend fun tradeAction(id: Long, action: String) = obj("POST", "/trades/$id/$action")

    suspend fun leaderboard(): Leaderboard {
        val o = obj("GET", "/leaderboard")
        val me = o.optJSONObject("me")
        return Leaderboard(
            day = o.str("day"),
            rows = o.optJSONArray("rows").objs { LeaderRow(it.optInt("rank"), it.optString("pseudo"), it.optInt("balance")) },
            myRank = me?.optInt("rank"),
            myBalance = me?.optInt("balance"),
        )
    }
}

// =====================================================================
// Synchronisation : règle les paris quand une note arrive + notifications
// =====================================================================

object OnlineSync {
    /** Envoie au serveur les résultats que ce relevé permet de connaître (sa propre note, stats de promo). */
    suspend fun reportFromReleve(prefs: Prefs, releve: Releve) {
        val client = OnlineClient(prefs)
        if (!client.enabled || !client.registered) return
        val evals = releve.modules.flatMap { it.evaluations }.associateBy { it.id }
        val pending = runCatching { client.pending() }.getOrNull() ?: return
        for (i in 0 until pending.length()) {
            val p = pending.getJSONObject(i)
            val e = evals[p.optString("evalId")] ?: continue
            if (!e.hasNote) continue // résultats pas encore publiés
            val n = e.note ?: continue
            val value = when (p.optString("kind")) {
                "note" -> n.numeric
                else -> when (p.optString("stat")) {
                    "min" -> n.min.toD()
                    "max" -> n.max.toD()
                    else -> n.moy.toD()
                }
            } ?: continue
            runCatching { client.report(p.optLong("betId"), value) }
        }
    }

    /** Événements depuis la dernière fois (paris gagnés, échanges reçus…). */
    suspend fun newEvents(prefs: Prefs): List<OnlineEvent> {
        val client = OnlineClient(prefs)
        if (!client.enabled || !client.registered) return emptyList()
        val list = runCatching { client.events(prefs.lastEventId) }.getOrNull() ?: return emptyList()
        list.maxOfOrNull { it.id }?.let { prefs.lastEventId = it }
        return list
    }

    fun describe(e: OnlineEvent): Pair<String, String>? {
        val p = e.payload
        return when (e.type) {
            "bet_won" -> "Pari gagné : +${p.optInt("payout")} 🪙" to p.optString("question")
            "bet_lost" -> "Pari perdu (−${p.optInt("stake")} 🪙)" to "${p.optString("question")} — résultat : ${p.optString("result")}"
            "bet_refund" -> "Mise remboursée (${p.optInt("stake")} 🪙)" to "${p.optString("question")} — placée trop près du résultat, ou pari annulé"
            "bet_cancelled" -> "Pari annulé : ${p.optInt("stake")} 🪙 remboursés" to "${p.optString("by")} a annulé « ${p.optString("question")} »"
            "friend_request" -> "Demande d'ami" to "${p.optString("from")} veut t'ajouter en ami"
            "friend_accepted" -> "Nouvel ami" to "${p.optString("by")} a accepté ta demande"
            "bet_new" -> "Nouveau pari de ${p.optString("by")}" to p.optString("question")
            "trade_offer" -> "Proposition d'échange" to "${p.optString("from")} te propose un échange"
            "trade_accepted" -> "Échange accepté" to "${p.optString("by")} a accepté ton échange"
            "trade_declined" -> "Échange refusé" to "${p.optString("by")} a refusé ton échange"
            "table_open" -> "Table de blackjack ouverte" to "${p.optString("by")} t'attend à sa table"
            else -> null
        }
    }
}
