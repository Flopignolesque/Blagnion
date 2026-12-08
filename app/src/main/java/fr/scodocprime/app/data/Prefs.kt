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

    // Emploi du temps (flopEDT)
    var edtDept: String?
        get() = sp.getString("edtDept", null)
        set(v) = sp.edit { putString("edtDept", v) }
    var edtGroup: String?
        get() = sp.getString("edtGroup", null)
        set(v) = sp.edit { putString("edtGroup", v) }
    var edtCompactWeek: Boolean
        get() = sp.getBoolean("edtCompactWeek", false)
        set(v) = sp.edit { putBoolean("edtCompactWeek", v) }
    var edtShowMenu: Boolean
        get() = sp.getBoolean("edtShowMenu", true)
        set(v) = sp.edit { putBoolean("edtShowMenu", v) }

    // Messagerie Partage (Zimbra)
    /** Adresse du webmail (https://hôte), apprise au premier passage dans l'onglet Mails. */
    var partageBase: String?
        get() = sp.getString("partageBase", null)
        set(v) = sp.edit { putString("partageBase", v) }
    var mailCache: String?
        get() = sp.getString("mailCache", null)
        set(v) = sp.edit { putString("mailCache", v) }
    var mailCachedAt: Long
        get() = sp.getLong("mailCachedAt", 0L)
        set(v) = sp.edit { putLong("mailCachedAt", v) }
    /** Date du mail le plus récent déjà vu par le worker (0 = jamais vérifié). */
    var mailLastSeen: Long
        get() = sp.getLong("mailLastSeen", 0L)
        set(v) = sp.edit { putLong("mailLastSeen", v) }
    /** Mails ouverts dans l'appli (l'API REST ne les marque pas lus côté serveur). */
    var mailRead: Set<String>
        get() = sp.getStringSet("mailRead", emptySet()) ?: emptySet()
        set(v) = sp.edit { putStringSet("mailRead", v) }
    /** Autres CAS acceptés par l'utilisateur pour remplir ses identifiants (ENT, Iris…). */
    var extraCasHosts: Set<String>
        get() = sp.getStringSet("extraCasHosts", emptySet()) ?: emptySet()
        set(v) = sp.edit { putStringSet("extraCasHosts", v) }
    /** Le CAS a refusé les identifiants enregistrés : plus d'envoi automatique tant qu'ils ne sont pas changés. */
    var credsRejected: Boolean
        get() = sp.getBoolean("credsRejected", false)
        set(v) = sp.edit { putBoolean("credsRejected", v) }
    /** La messagerie ne s'affiche qu'en se présentant comme un ordinateur sur ce téléphone (constaté par l'appli). */
    var mailDesktopUa: Boolean
        get() = sp.getBoolean("mailDesktopUa", false)
        set(v) = sp.edit { putBoolean("mailDesktopUa", v) }
    var mailNotif: Boolean
        get() = sp.getBoolean("mailNotif", true)
        set(v) = sp.edit { putBoolean("mailNotif", v) }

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
        get() = sp.getInt("theme", 0).let { if (it == 3) 2 else it } // ancien mode AMOLED → sombre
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

    // Thème équipé
    /** Thème équipé (un thème supprimé depuis est remplacé par « Normal » via Themes.byId). */
    var activeTheme: String
        get() = sp.getString("activeTheme", null) ?: if (palette == 99) "kawaii" else "auto"
        set(v) = sp.edit { putString("activeTheme", v) }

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
