package fr.scodocprime.app.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("scodocprime", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = sp.getString("baseUrl", null) ?: DEFAULT_URL
        set(v) = sp.edit { putString("baseUrl", v) }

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

    var mailLastSeen: Long
        get() = sp.getLong("mailLastSeen", 0L)
        set(v) = sp.edit { putLong("mailLastSeen", v) }
    var extraCasHosts: Set<String>
        get() = sp.getStringSet("extraCasHosts", emptySet()) ?: emptySet()
        set(v) = sp.edit { putStringSet("extraCasHosts", v) }
    var credsRejected: Boolean
        get() = sp.getBoolean("credsRejected", false)
        set(v) = sp.edit { putBoolean("credsRejected", v) }
    var casFails: Int
        get() = sp.getInt("casFails", 0)
        set(v) = sp.edit { putInt("casFails", v) }
    var mailFails: Int
        get() = sp.getInt("mailFails", 0)
        set(v) = sp.edit { putInt("mailFails", v) }
    var mailCredsRejected: Boolean
        get() = sp.getBoolean("mailCredsRejected", false)
        set(v) = sp.edit { putBoolean("mailCredsRejected", v) }
    var mailTroubleNotified: Boolean
        get() = sp.getBoolean("mailTroubleNotified", false)
        set(v) = sp.edit { putBoolean("mailTroubleNotified", v) }
    var examLinks: Map<String, String>
        get() = runCatching { JSONObject(sp.getString("examLinks", null) ?: "{}").let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }.getOrDefault(emptyMap())
        set(v) = sp.edit { putString("examLinks", JSONObject(v).toString()) }
    var mailNotif: Boolean
        get() = sp.getBoolean("mailNotif", false)
        set(v) = sp.edit { putBoolean("mailNotif", v) }

    var navLayout: NavLayout
        get() = NavLayout.parse(sp.getString("navLayout", null))
        set(v) = sp.edit { putString("navLayout", v.serialize()) }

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

    var notesOnLockScreen: Boolean
        get() = sp.getBoolean("notesOnLockScreen", false)
        set(v) = sp.edit { putBoolean("notesOnLockScreen", v) }
    var lockTries: Int
        get() = sp.getInt("lockTries", 0)
        set(v) = sp.edit(commit = true) { putInt("lockTries", v) }
    var devMode: Boolean
        get() = sp.getBoolean("devMode", false)
        set(v) = sp.edit { putBoolean("devMode", v) }
    var loggedOut: Boolean
        get() = sp.getBoolean("loggedOut", false)
        set(v) = sp.edit(commit = true) { putBoolean("loggedOut", v) }

    fun wipePersonal(keepUser: Boolean) = sp.edit(commit = true) {
        sp.all.keys.filter { k ->
            k.startsWith("cache_") || k.startsWith("snap_") || k.startsWith("arch_") || k in PERSONAL || (k == "credUser" && !keepUser)
        }.forEach { remove(it) }
        putBoolean("mailNotif", false)
    }

    var authExpiredNotified: Boolean
        get() = sp.getBoolean("authNotified", false)
        set(v) = sp.edit { putBoolean("authNotified", v) }
    var pendingUpdate: AppUpdate?
        get() = sp.getString("pendingUpdate", null)?.let { AppUpdate.fromJson(it) }
        set(v) = sp.edit { if (v == null) remove("pendingUpdate") else putString("pendingUpdate", v.toJson()) }
    var updateCheckedAt: Long
        get() = sp.getLong("updateCheckedAt", 0L)
        set(v) = sp.edit { putLong("updateCheckedAt", v) }
    var updateSnoozedUntil: Long
        get() = sp.getLong("updateSnoozedUntil", 0L)
        set(v) = sp.edit { putLong("updateSnoozedUntil", v) }
    var lastCheck: Long
        get() = sp.getLong("lastCheck", 0L)
        set(v) = sp.edit { putLong("lastCheck", v) }

    var autoLogin: Boolean
        get() = sp.getBoolean("autoLogin", true)
        set(v) = sp.edit { putBoolean("autoLogin", v) }
    var lockEnabled: Boolean
        get() = sp.getBoolean("lock", false)
        set(v) = sp.edit { putBoolean("lock", v) }
    var lockDelaySec: Int
        get() = sp.getInt("lockDelay", 0)
        set(v) = sp.edit { putInt("lockDelay", v) }
    var theme: Int
        get() = sp.getInt("theme", 0).let { if (it == 3) 2 else it }
        set(v) = sp.edit { putInt("theme", v) }

    var casHost: String?
        get() = sp.getString("casHost", null)
        set(v) = sp.edit { putString("casHost", v) }

    var palette: Int
        get() = sp.getInt("palette", 0)
        set(v) = sp.edit { putInt("palette", v) }
    var secretTaps: Int
        get() = sp.getInt("secretTaps", 0)
        set(v) = sp.edit { putInt("secretTaps", v) }

    var activeTheme: String
        get() = sp.getString("activeTheme", null) ?: if (palette == 99) "kawaii" else "auto"
        set(v) = sp.edit { putString("activeTheme", v) }

    var credUser: String?
        get() = sp.getString("credUser", null)
        set(v) = sp.edit { putString("credUser", v) }
    var credPass: String?
        get() = sp.getString("credPass", null)
        set(v) = sp.edit { putString("credPass", v) }

    fun snapshot(sem: String): Map<String, String>? {
        val s = sp.getString("snap_$sem", null) ?: return null
        val o = JSONObject(s)
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun saveSnapshot(sem: String, map: Map<String, String>) =
        sp.edit(commit = true) { putString("snap_$sem", JSONObject(map).toString()) }

    fun events(): List<NoteEvent> = NoteEvent.listFromJson(sp.getString("events", null))
    fun saveEvents(l: List<NoteEvent>) = sp.edit(commit = true) { putString("events", NoteEvent.listToJson(l)) }

    companion object {
        private val PERSONAL = setOf(
            "credPass", "events", "selectedSem", "examLinks", "mailLastSeen", "credsRejected", "mailCredsRejected",
            "mailTroubleNotified", "authNotified", "lastCheck", "casFails", "mailFails", "pendingUpdate", "lockTries",
        )
    }

    fun cachedSemestres(): String? = sp.getString("cache_sems", null)
    fun cacheSemestres(json: String) = sp.edit { putString("cache_sems", json) }
    fun cachedReleve(sem: String): String? = sp.getString("cache_rel_$sem", null)
    fun cacheReleve(sem: String, json: String) = sp.edit { putString("cache_rel_$sem", json) }
}
