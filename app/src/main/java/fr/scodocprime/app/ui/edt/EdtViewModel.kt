package fr.scodocprime.app.ui.edt

import android.app.Application
import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.scodocprime.app.data.Prefs
import fr.scodocprime.app.edt.Course
import fr.scodocprime.app.edt.DayMenu
import fr.scodocprime.app.edt.DayRef
import fr.scodocprime.app.edt.FALLBACK_DEPARTMENTS
import fr.scodocprime.app.edt.Filter
import fr.scodocprime.app.edt.FlopClient
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.GroupIndex
import fr.scodocprime.app.edt.GroupKey
import fr.scodocprime.app.edt.HttpFetcher
import fr.scodocprime.app.edt.IsoWeek
import fr.scodocprime.app.edt.Stored
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.courseOrder
import fr.scodocprime.app.edt.dateOf
import fr.scodocprime.app.edt.defaultDay
import fr.scodocprime.app.edt.departmentsForTarget
import fr.scodocprime.app.edt.displayWeekFor
import fr.scodocprime.app.edt.filterCourses
import fr.scodocprime.app.edt.weekDays
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LoadStatus { Loading, Ready, Error }

data class MetaState(val status: LoadStatus = LoadStatus.Loading, val index: GroupIndex? = null, val tutors: Map<String, Tutor> = emptyMap())

data class WeekState(val status: LoadStatus = LoadStatus.Loading, val courses: List<Course> = emptyList(), val updatedAt: Long? = null)

class EdtViewModel(app: Application) : AndroidViewModel(app) {
    val client = sharedClient(app)
    val prefs = Prefs(app)
    internal var today: () -> LocalDate = { LocalDate.now() }

    var dept by mutableStateOf<String?>(null)
        private set
    var target by mutableStateOf<Target?>(null)
        private set
    var meta by mutableStateOf(MetaState())
        private set
    var week by mutableStateOf(displayWeekFor(today()))
        private set
    var day by mutableStateOf(DayRef.M)
    var data by mutableStateOf(WeekState())
        private set
    var menu by mutableStateOf<List<DayMenu>>(emptyList())
        private set

    var dir by mutableIntStateOf(0)
    var refreshFailed by mutableStateOf(false)
    var pulling by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    private var rooms by mutableStateOf<Set<String>>(emptySet())
    private var guests by mutableStateOf<Map<String, Tutor>>(emptyMap())
    val tutors: Map<String, Tutor> get() = guests + meta.tutors

    private var pendingDay: DayRef? = null
    private var weekJob: Job? = null
    private var loadedAt = 0L
    private var openedOn: LocalDate = today()

    val courses: List<Course> by derivedStateOf {
        val t = target ?: return@derivedStateOf emptyList()
        if (data.status != LoadStatus.Ready) return@derivedStateOf emptyList()
        val f = when (t) {
            is Target.Group -> meta.index?.let { Filter.Group(t.key, it) } ?: return@derivedStateOf emptyList()
            is Target.Tutor -> Filter.Tutor(t.id)
            is Target.Room -> Filter.Room(rooms + t.id)
            is Target.Module -> Filter.Module(t.id)
        }
        filterCourses(data.courses, f)
    }

    val days: List<DayRef> by derivedStateOf { weekDays(courses) }

    fun bind(dept: String, target: Target, week: IsoWeek?, day: DayRef? = null, fresh: Boolean = false) {
        if (this.dept == dept && this.target == target) {
            if (fresh) goWeek(week ?: displayWeekFor(today()), day)
            return
        }
        val deptChanged = this.dept != dept
        this.dept = dept
        this.target = target
        if (deptChanged) meta = MetaState()
        if (meta.status != LoadStatus.Ready) loadMeta()
        goWeek(week ?: displayWeekFor(today()), day)
        loadMenu()
    }

    fun openGroup(dept: String, key: GroupKey) {
        prefs.edtDept = dept
        prefs.edtGroup = key
        bind(dept, Target.Group(key), null)
    }

    private fun loadMeta() {
        val d = dept ?: return
        val had = meta.status == LoadStatus.Ready
        if (!had) meta = MetaState(LoadStatus.Loading)
        viewModelScope.launch {
            if (!had) client.storedGroupIndex(d)?.let { index ->
                val known = client.storedTutors(d).associateBy { it.username }
                if (dept == d) meta = MetaState(LoadStatus.Ready, index, known)
            }
            val fresh = try {
                val index = client.groupIndex(d)
                val tutors = try { client.tutors(d) } catch (e: FlopError) { emptyList() }
                MetaState(LoadStatus.Ready, index, tutors.associateBy { it.username })
            } catch (e: FlopError) {
                if (meta.status == LoadStatus.Ready) null else MetaState(LoadStatus.Error)
            }
            if (fresh != null && dept == d) meta = fresh
        }
    }

    private fun loadMenu() {
        if (!prefs.edtShowMenu) {
            menu = emptyList()
            return
        }
        viewModelScope.launch { menu = client.crousMenu() }
    }

    fun goWeek(w: IsoWeek, nextDay: DayRef? = null) {
        openedOn = today()
        val a = dateOf(w, DayRef.M)
        val b = dateOf(week, DayRef.M)
        dir = a.compareTo(b).coerceIn(-1, 1)
        week = w
        pendingDay = nextDay
        day = nextDay ?: defaultDay(w, weekDays(emptyList()), today())
        load(w, silent = false)
    }

    fun pickDay(d: DayRef) {
        dir = if (days.indexOf(d) >= days.indexOf(day)) 1 else -1
        day = d
        if (data.status == LoadStatus.Loading) pendingDay = d
    }

    fun swipeDay(step: Int) {
        val i = days.indexOf(day) + step
        if (i in days.indices) {
            dir = step
            day = days[i]
            if (data.status == LoadStatus.Loading) pendingDay = day
        } else {
            goWeek(addWeeks(week, step), if (step > 0) DayRef.M else DayRef.F)
        }
    }

    private suspend fun stored(depts: List<String>, w: IsoWeek): Stored<List<Course>>? {
        val weeks = depts.mapNotNull { client.storedCourses(it, w) }
        return if (weeks.isEmpty()) null else Stored(weeks.minOf { it.at }, weeks.flatMap { it.value }.distinctBy { it.id }.sortedWith(courseOrder))
    }

    private suspend fun nameGuests(depts: List<String>) {
        if (depts.isEmpty() || courses.flatMap { it.tutors }.all { it in tutors }) return
        guests = depts.flatMap { try { client.tutors(it) } catch (e: FlopError) { emptyList() } }.associateBy { it.username }
    }

    private fun load(w: IsoWeek, silent: Boolean) {
        val d = dept ?: return
        val t = target ?: return
        weekJob?.cancel()
        if (!silent) data = WeekState(LoadStatus.Loading)
        var placed = silent
        fun show(list: List<Course>, at: Long?) {
            data = WeekState(LoadStatus.Ready, list, at)
            if (placed) return
            placed = true
            val next = pendingDay
            pendingDay = null
            day = next?.takeIf { it in days } ?: defaultDay(w, days, today())
        }
        busy = true
        weekJob = viewModelScope.launch {
            val known = if (t is Target.Tutor) client.storedTutors(d) else emptyList()
            if (!silent) stored(departmentsForTarget(t, d, known, FALLBACK_DEPARTMENTS), w)?.let { show(it.value, it.at) }
            try {
                val depts = client.departmentsOf(t, d)
                val weeks = coroutineScope {
                    val shared = async { if (t is Target.Room) client.roomsSharing(t.id, depts) else emptySet() }
                    val all = depts.map { async { try { client.courses(it, w) } catch (e: FlopError) { if (it == d) throw e else null } } }.awaitAll()
                    rooms = shared.await()
                    all
                }
                val old = depts.mapNotNull { client.offlineSince(client.scheduledCoursesPath(it, w)) }.minOrNull()
                show(weeks.filterNotNull().flatten().distinctBy { it.id }.sortedWith(courseOrder), old ?: withContext(Dispatchers.IO) { client.fetchedAt(d, w) })
                refreshFailed = old != null || null in weeks
                if (!refreshFailed) loadedAt = System.currentTimeMillis()
                nameGuests(depts - d)
            } catch (e: FlopError) {
                if (data.status != LoadStatus.Ready) data = WeekState(LoadStatus.Error)
                refreshFailed = true
            }
            pulling = false
            busy = false
            if (!refreshFailed) try { client.courses(d, addWeeks(w, 1)) } catch (e: FlopError) { }
        }
    }

    fun retry() {
        if (meta.status == LoadStatus.Error) loadMeta()
        load(week, silent = false)
    }

    fun refresh() {
        if (dept == null) return
        client.clearMemory()
        loadMeta()
        load(week, silent = data.status == LoadStatus.Ready)
        if (prefs.edtShowMenu) loadMenu()
    }

    fun pull() {
        pulling = true
        refresh()
    }

    fun refreshOnResume() {
        if (dept == null) return
        val now = today()
        if (openedOn != now) {
            client.clearMemory()
            if (meta.status == LoadStatus.Error) loadMeta()
            goWeek(displayWeekFor(now))
            loadMenu()
            return
        }
        if (weekJob?.isActive == true) return
        if (meta.status == LoadStatus.Error) loadMeta()
        if (data.status == LoadStatus.Error) load(week, silent = false)
        else if (System.currentTimeMillis() - loadedAt > RESUME_MS) {
            client.clearMemory()
            load(week, silent = true)
        }
        if (menu.isEmpty() && prefs.edtShowMenu) loadMenu()
    }

    companion object {
        private const val RESUME_MS = 60_000L

        @Volatile private var shared: FlopClient? = null

        fun sharedClient(ctx: Context): FlopClient = shared ?: synchronized(this) {
            shared ?: FlopClient(HttpFetcher, storage(ctx.applicationContext)).also { shared = it }
        }

        private fun storage(ctx: Context): File {
            val dir = File(ctx.filesDir, "edt")
            val old = File(ctx.cacheDir, "edt")
            if (!dir.exists() && old.exists()) old.renameTo(dir)
            return dir
        }
    }
}
