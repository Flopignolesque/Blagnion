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
        get() = sp.getInt("theme", 0)
        set(v) = sp.edit { putInt("theme", v) }

    var casHost: String?
        get() = sp.getString("casHost", null)?.takeIf { KnownSites.mayBeCas(baseUrl, it) } ?: KnownSites.defaultCas(baseUrl)
        set(v) = sp.edit { if (v == null || !KnownSites.mayBeCas(baseUrl, v)) remove("casHost") else putString("casHost", v) }

    var palette: Int
        get() = sp.getInt("palette", 0)
        set(v) = sp.edit { putInt("palette", v) }

    var activeTheme: String
        get() = sp.getString("activeTheme", null) ?: if (palette == 99) "kawaii" else "auto"
        set(v) = sp.edit { putString("activeTheme", v) }

    var kawaiiUnlocked: Boolean
        get() {
            if (sp.getBoolean("kawaiiUnlocked", false)) return true
            if (activeTheme != "kawaii") return false
            kawaiiUnlocked = true
            return true
        }
        set(v) = sp.edit { putBoolean("kawaiiUnlocked", v) }

    var credUser: String?
        get() = sp.getString("credUser", null)
        set(v) = sp.edit { putString("credUser", v) }
    var credPass: String?
        get() = sp.getString("credPass", null)
        set(v) = sp.edit { putString("credPass", v) }

    private fun secret(key: String): String? {
        val v = sp.getString(key, null) ?: return null
        if (!v.startsWith(SEALED)) {
            putSecret(key, v, commit = true)
            return v
        }
        val text = try {
            Crypto.open(v.removePrefix(SEALED), Crypto.DATA, key)
        } catch (_: Exception) {
            return null
        }
        if (text == null) sp.edit(commit = true) { remove(key) }
        return text
    }

    private fun putSecret(key: String, value: String, commit: Boolean = false) {
        val sealed = runCatching { SEALED + Crypto.encrypt(value, Crypto.DATA, key) }.getOrNull()
        sp.edit(commit = commit) { if (sealed == null) remove(key) else putString(key, sealed) }
    }

    fun sealPersonal() {
        sp.all.forEach { (k, v) -> if (v is String && isSecret(k) && !v.startsWith(SEALED)) putSecret(k, v, commit = true) }
    }

    fun snapshot(sem: String): Map<String, String>? {
        val s = secret("snap_$sem") ?: return null
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return null
        return o.keys().asSequence().associateWith { o.getString(it) }
    }

    fun saveSnapshot(sem: String, map: Map<String, String>) = putSecret("snap_$sem", JSONObject(map).toString(), commit = true)

    fun events(): List<NoteEvent> = NoteEvent.listFromJson(secret("events"))
    private fun saveEvents(l: List<NoteEvent>) = putSecret("events", NoteEvent.listToJson(l), commit = true)

    fun updateEvents(change: (List<NoteEvent>) -> List<NoteEvent>): List<NoteEvent> = synchronized(EVENTS_LOCK) {
        val old = events()
        change(old).also { if (it != old) saveEvents(it) }
    }

    companion object {
        private val EVENTS_LOCK = Any()
        private const val SEALED = "s1:"
        private fun isSecret(k: String) = k == "events" || k == "cache_sems" || k.startsWith("cache_rel_") || k.startsWith("snap_")
        private val PERSONAL = setOf(
            "credPass", "events", "selectedSem", "examLinks", "mailLastSeen", "credsRejected", "mailCredsRejected",
            "mailTroubleNotified", "authNotified", "lastCheck", "casFails", "mailFails", "pendingUpdate", "lockTries",
        )
    }

    fun cachedSemestres(): String? = secret("cache_sems")
    fun cacheSemestres(json: String) = putSecret("cache_sems", json)
    fun cachedReleve(sem: String): String? = secret("cache_rel_$sem")
    fun cacheReleve(sem: String, json: String) = putSecret("cache_rel_$sem", json)

    fun hasCachedSemestres(): Boolean = sp.contains("cache_sems")
}
