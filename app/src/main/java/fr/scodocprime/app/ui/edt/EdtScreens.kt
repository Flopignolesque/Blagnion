package fr.scodocprime.app.ui.edt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.scodocprime.app.edt.DayRef
import fr.scodocprime.app.edt.IsoWeek
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.savedGroupOrNull
import fr.scodocprime.app.ui.CapFont
import fr.scodocprime.app.ui.Fresh
import fr.scodocprime.app.ui.Freshness
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Route
import fr.scodocprime.app.ui.Tab
import fr.scodocprime.app.ui.ThemedRefreshIndicator

@Composable
fun EdtTab(vm: MainViewModel) {
    val evm: EdtViewModel = viewModel(key = "edt-own")
    val prefs = evm.prefs
    var picking by rememberSaveable { mutableStateOf(prefs.edtDept == null || prefs.edtGroup == null) }
    var gone by rememberSaveable { mutableStateOf(false) }
    val hasSaved = prefs.edtDept != null && prefs.edtGroup != null

    LaunchedEffect(picking) {
        val d = prefs.edtDept
        val g = prefs.edtGroup
        if (!picking && d != null && g != null) evm.bind(d, Target.Group(g), null)
    }
    LaunchedEffect(vm.groupPickAsked) {
        if (!vm.groupPickAsked) return@LaunchedEffect
        vm.groupPickAsked = false
        picking = true
    }
    val index = evm.meta.index
    LaunchedEffect(index) {
        val t = evm.target
        if (index != null && t is Target.Group && t.key == prefs.edtGroup && savedGroupOrNull(index, t.key) == null) {
            gone = true
            picking = true
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { evm.refreshOnResume() }
    val fresh = Fresh(evm.data.updatedAt, evm.refreshFailed, evm.busy).takeUnless { picking }
    LaunchedEffect(fresh) { if (fresh == null) vm.edtFresh.remove(Tab.Edt) else vm.edtFresh[Tab.Edt] = fresh }
    val tick = vm.edtRefreshTick
    val firstTick = remember { tick }
    LaunchedEffect(tick) { if (tick != firstTick) evm.refresh() }
    BackHandler(enabled = picking && hasSaved) { picking = false }

    EdtSurface {
        if (picking) {
            GroupPicker(
                client = evm.client,
                initialDept = prefs.edtDept,
                gone = gone,
                onPick = { d, k -> evm.openGroup(d, k); gone = false; picking = false },
                onCancel = if (hasSaved) ({ picking = false }) else null,
            )
        } else {
            TimetableView(
                evm,
                onChangeTarget = { picking = true },
                onOpenTimetable = { d, t, c -> vm.open(Route.EdtTimetable(d, t, c.week, c.day)) },
                onOpenLister = { d, t -> vm.open(Route.EdtLister(d, t)) },
                onSearch = { vm.open(Route.EdtSearch) },
                onMenu = { vm.open(Route.Menu(it)) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdtTimetableScreen(vm: MainViewModel, dept: String, target: Target, week: IsoWeek?, day: DayRef?) {
    val evm: EdtViewModel = viewModel(key = "edt-$dept-$target-${week?.year}-${week?.week}-$day")
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(dept, target) {
        evm.bind(dept, target, week, day, fresh = !opened)
        opened = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { evm.refreshOnResume() }
    EdtScaffold("Emploi du temps", Fresh(evm.data.updatedAt, evm.refreshFailed, evm.busy)) {
        TimetableView(
            evm,
            onChangeTarget = null,
            onOpenTimetable = { d, t, c -> vm.open(Route.EdtTimetable(d, t, c.week, c.day)) },
            onOpenLister = { d, t -> vm.openOrBack(Route.EdtLister(d, t)) { it == Route.EdtLister(d, t) } },
            onSearch = { vm.open(Route.EdtSearch) },
            onMenu = { vm.open(Route.Menu(it)) },
        )
    }
}

@Composable
fun EdtListerScreen(vm: MainViewModel, dept: String, target: Target) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    EdtScaffold("Prochains cours") {
        EdtLister(
            client, dept, target,
            own = vm.prefs.edtGroup?.takeIf { target is Target.Module && vm.prefs.edtDept == dept },
            onWeek = { vm.openOrBack(Route.EdtTimetable(dept, target, null)) { it is Route.EdtTimetable && it.dept == dept && it.target == target } },
            onTimetable = { d, t, c -> vm.open(Route.EdtTimetable(d, t, c.week, c.day)) },
            onLister = { d, t -> vm.open(Route.EdtLister(d, t)) },
        )
    }
}

@Composable
fun EdtSearchScreen(vm: MainViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    val prefs = remember { fr.scodocprime.app.data.Prefs(ctx) }
    EdtScaffold("Chercher") {
        EdtSearch(client, prefs.edtDept) { d, t -> vm.open(Route.EdtTimetable(d, t, null)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdtScaffold(title: String, fresh: Fresh = Fresh(), content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    CapFont {
                        Column {
                            Text(title, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Freshness(fresh.at, fresh.failed, fresh.busy)
                        }
                    }
                },
            )
        },
    ) { pad ->
        EdtSurface(Modifier.padding(pad)) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullBox(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing, onRefresh = onRefresh, state = state, modifier = Modifier.fillMaxSize(),
        indicator = { ThemedRefreshIndicator(refreshing, state.distanceFraction, Modifier.align(Alignment.TopCenter)) },
    ) { content() }
}
