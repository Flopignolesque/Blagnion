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
import fr.scodocprime.app.edt.Filter
import fr.scodocprime.app.edt.FlopClient
import fr.scodocprime.app.edt.FlopError
import fr.scodocprime.app.edt.GroupIndex
import fr.scodocprime.app.edt.GroupKey
import fr.scodocprime.app.edt.HttpFetcher
import fr.scodocprime.app.edt.IsoWeek
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.Tutor
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.dateOf
import fr.scodocprime.app.edt.defaultDay
import fr.scodocprime.app.edt.displayWeekFor
import fr.scodocprime.app.edt.filterCourses
import fr.scodocprime.app.edt.weekDays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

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
            is Target.Room -> Filter.Room(t.id)
            is Target.Module -> Filter.Module(t.id)
        }
        filterCourses(data.courses, f)
    }

    val days: List<DayRef> by derivedStateOf { weekDays(courses) }

    fun bind(dept: String, target: Target, week: IsoWeek?, fresh: Boolean = false) {
        if (this.dept == dept && this.target == target) {
            if (fresh) goWeek(week ?: displayWeekFor(today()))
            return
        }
        val deptChanged = this.dept != dept
        this.dept = dept
        this.target = target
        if (deptChanged) meta = MetaState()
        if (meta.status != LoadStatus.Ready) loadMeta()
        goWeek(week ?: displayWeekFor(today()))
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
        load(w, silent = false)
    }

    fun swipeDay(step: Int) {
        val i = days.indexOf(day) + step
        if (i in days.indices) {
            dir = step
            day = days[i]
        } else {
            goWeek(addWeeks(week, step), if (step > 0) DayRef.M else DayRef.F)
        }
    }

    private fun load(w: IsoWeek, silent: Boolean) {
        val d = dept ?: return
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
        weekJob = viewModelScope.launch {
            if (!silent) client.storedCourses(d, w)?.let { show(it.value, it.at) }
            try {
                val list = client.courses(d, w)
                val old = client.offlineSince(client.scheduledCoursesPath(d, w))
                show(list, old ?: withContext(Dispatchers.IO) { client.fetchedAt(d, w) })
                refreshFailed = old != null
                if (old == null) loadedAt = System.currentTimeMillis()
            } catch (e: FlopError) {
                if (data.status != LoadStatus.Ready) data = WeekState(LoadStatus.Error)
                refreshFailed = true
            }
            pulling = false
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
