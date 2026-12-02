package fr.scodocprime.app.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("scodocprime", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = sp.getString("baseUrl", null) ?: DEFAULT_URL
        set(v) = sp.edit { putString("baseUrl", v) }

    var selectedSem: String?
        get() = sp.getString("selectedSem", null)
        set(v) = sp.edit { putString("selectedSem", v) }

    // Notifications
    var notifEnabled: Boolean
        get() = sp.getBoolean("notif", true)
        set(v) = sp.edit { putBoolean("notif", v) }
    var freqMinutes: Int
        get() = sp.getInt("freq", 30)
        set(v) = sp.edit { putInt("freq", v) }
    var quietEnabled: Boolean
        get() = sp.getBoolean("quiet", false)
        set(v) = sp.edit { putBoolean("quiet", v) }
    var quietStart: Int
        get() = sp.getInt("quietStart", 22)
        set(v) = sp.edit { putInt("quietStart", v) }
    var quietEnd: Int
        get() = sp.getInt("quietEnd", 7)
        set(v) = sp.edit { putInt("quietEnd", v) }

    fun isQuietNow(hour: Int): Boolean {
        if (!quietEnabled) return false
        val s = quietStart
        val e = quietEnd
        return if (s == e) false else if (s < e) hour in s until e else hour >= s || hour < e
    }

    var authExpiredNotified: Boolean
        get() = sp.getBoolean("authNotified", false)
        set(v) = sp.edit { putBoolean("authNotified", v) }
    var lastCheck: Long
        get() = sp.getLong("lastCheck", 0L)
        set(v) = sp.edit { putLong("lastCheck", v) }

    // Sécurité / apparence
    var autoLogin: Boolean
        get() = sp.getBoolean("autoLogin", true)
        set(v) = sp.edit { putBoolean("autoLogin", v) }
    var lockEnabled: Boolean
        get() = sp.getBoolean("lock", false)
        set(v) = sp.edit { putBoolean("lock", v) }
    var lockDelaySec: Int
        get() = sp.getInt("lockDelay", 0)
        set(v) = sp.edit { putInt("lockDelay", v) }
    /** 0 = système, 1 = clair, 2 = sombre */
    var theme: Int
        get() = sp.getInt("theme", 0)
        set(v) = sp.edit { putInt("theme", v) }

    /** Hôte du CAS de la fac, appris à la première connexion réussie (seul site qui reçoit le mot de passe). */
    var casHost: String?
        get() = sp.getString("casHost", null)
        set(v) = sp.edit { putString("casHost", v) }

    /** Palette : 0 = auto (Material You), 1..5 = couleurs, 99 = secret kawaii */
    var palette: Int
        get() = sp.getInt("palette", 0)
        set(v) = sp.edit { putInt("palette", v) }
    var secretTaps: Int
        get() = sp.getInt("secretTaps", 0)
        set(v) = sp.edit { putInt("secretTaps", v) }
    var secretUnlocked: Boolean
        get() = sp.getBoolean("secretUnlocked", false)
        set(v) = sp.edit { putBoolean("secretUnlocked", v) }

    // Collection de thèmes (tirages)
    /** Thème équipé. Migre l'ancienne palette au premier lancement. */
    var activeTheme: String
        get() = sp.getString("activeTheme", null)?.let { if (it == "australie") "glitch" else it } ?: when (palette) {
            99 -> "kawaii"
            1 -> "bleu"
            2 -> "violet"
            3 -> "vert"
            4 -> "orange"
            5 -> "rose"
            else -> "auto"
        }
        set(v) = sp.edit { putString("activeTheme", v) }

    /** id du thème -> nombre d'exemplaires obtenus. */
    fun owned(): MutableMap<String, Int> {
        val s = sp.getString("owned", null)
        val map = mutableMapOf<String, Int>()
        if (s != null) {
            val o = JSONObject(s)
            o.keys().forEach { map[it] = o.optInt(it) }
            // Le thème Australie a été remplacé par Glitch.
            map.remove("australie")?.let { map["glitch"] = it }
        } else if (secretUnlocked) {
            map["kawaii"] = 1 // débloqué avec l'ancien système des 1000 clics
        }
        return map
    }

    fun saveOwned(map: Map<String, Int>) = sp.edit(commit = true) { putString("owned", JSONObject(map).toString()) }

    var shards: Int
        get() = sp.getInt("shards", 0)
        set(v) = sp.edit { putInt("shards", v) }
    var totalRolls: Int
        get() = sp.getInt("totalRolls", 0)
        set(v) = sp.edit { putInt("totalRolls", v) }
    /** Tirages depuis le dernier Légendaire (garantie Légendaire). */
    var pityLeg: Int
        get() = sp.getInt("pityLeg", 0)
        set(v) = sp.edit { putInt("pityLeg", v) }
    /** Tirages depuis le dernier Rare ou mieux (garantie). */
    var pity: Int
        get() = sp.getInt("pity", 0)
        set(v) = sp.edit { putInt("pity", v) }

    // Mode en ligne (Scoins, paris, boutique)
    var onlineToken: String?
        get() = sp.getString("onlineToken", null)
        set(v) = sp.edit { putString("onlineToken", v) }
    var onlineMeCache: String?
        get() = sp.getString("onlineMe", null)
        set(v) = sp.edit { putString("onlineMe", v) }
    /** Thèmes de la boutique possédés (copie locale de ce que dit le serveur). */
    var shopOwned: Set<String>
        get() = sp.getStringSet("shopOwned", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit { putStringSet("shopOwned", v) }
    var lastEventId: Long
        get() = sp.getLong("lastEventId", 0L)
        set(v) = sp.edit { putLong("lastEventId", v) }
    var selectedGroup: Long
        get() = sp.getLong("selectedGroup", 0L)
        set(v) = sp.edit { putLong("selectedGroup", v) }

    // Contenu 18+ (option cachée) et sons
    var nsfwEnabled: Boolean
        get() = sp.getBoolean("nsfw", false)
        set(v) = sp.edit { putBoolean("nsfw", v) }
    var devOptions: Boolean
        get() = sp.getBoolean("devOptions", false)
        set(v) = sp.edit { putBoolean("devOptions", v) }
    var soundsEnabled: Boolean
        get() = sp.getBoolean("sounds", true)
        set(v) = sp.edit { putBoolean("sounds", v) }

    // Identifiants chiffrés (Android Keystore)
    var credUser: String?
        get() = sp.getString("credUser", null)
        set(v) = sp.edit { putString("credUser", v) }
    var credPass: String?
        get() = sp.getString("credPass", null)
        set(v) = sp.edit { putString("credPass", v) }

    // Instantanés et historique
    fun snapshot(sem: String): Map<String, String>? {
        val s = sp.getString("snap_$sem", null) ?: return null
        val o = JSONObject(s)
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun saveSnapshot(sem: String, map: Map<String, String>) =
        sp.edit(commit = true) { putString("snap_$sem", JSONObject(map).toString()) }

    fun events(): List<NoteEvent> = NoteEvent.listFromJson(sp.getString("events", null))
    fun saveEvents(l: List<NoteEvent>) = sp.edit(commit = true) { putString("events", NoteEvent.listToJson(l)) }

    fun cachedSemestres(): String? = sp.getString("cache_sems", null)
    fun cacheSemestres(json: String) = sp.edit { putString("cache_sems", json) }
    fun cachedReleve(sem: String): String? = sp.getString("cache_rel_$sem", null)
    fun cacheReleve(sem: String, json: String) = sp.edit { putString("cache_rel_$sem", json) }
}
