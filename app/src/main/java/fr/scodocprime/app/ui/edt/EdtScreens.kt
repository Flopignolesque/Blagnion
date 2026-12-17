package fr.scodocprime.app.ui.edt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.scodocprime.app.edt.IsoWeek
import fr.scodocprime.app.edt.Target
import fr.scodocprime.app.edt.savedGroupOrNull
import fr.scodocprime.app.ui.MainViewModel
import fr.scodocprime.app.ui.Route
import fr.scodocprime.app.ui.ThemedRefreshIndicator

@Composable
fun EdtTab(vm: MainViewModel) {
    val evm: EdtViewModel = viewModel(key = "edt-own")
    val prefs = evm.prefs
    var picking by remember { mutableStateOf(prefs.edtDept == null || prefs.edtGroup == null) }
    val hasSaved = prefs.edtDept != null && prefs.edtGroup != null

    LaunchedEffect(picking) {
        val d = prefs.edtDept
        val g = prefs.edtGroup
        if (!picking && d != null && g != null) evm.bind(d, Target.Group(g), null)
    }
    val index = evm.meta.index
    LaunchedEffect(index) {
        val t = evm.target
        if (index != null && t is Target.Group && t.key == prefs.edtGroup && savedGroupOrNull(index, t.key) == null) picking = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { evm.refreshOnResume() }
    DisposableEffect(Unit) { onDispose { evm.refreshFailed = false; vm.edtRefreshFailed = false } }
    LaunchedEffect(evm.refreshFailed) { vm.edtRefreshFailed = evm.refreshFailed }
    val tick = vm.edtRefreshTick
    val firstTick = remember { tick }
    LaunchedEffect(tick) { if (tick != firstTick) evm.refresh() }
    BackHandler(enabled = picking && hasSaved) { picking = false }

    EdtSurface {
        if (picking) {
            GroupPicker(
                client = evm.client,
                initialDept = prefs.edtDept,
                onPick = { d, k -> evm.openGroup(d, k); picking = false },
                onCancel = if (hasSaved) ({ picking = false }) else null,
            )
        } else {
            TimetableView(
                evm,
                onChangeTarget = { picking = true },
                onOpenTimetable = { t, w -> evm.dept?.let { vm.open(Route.EdtTimetable(it, t, w)) } },
                onOpenLister = { t -> evm.dept?.let { vm.open(Route.EdtLister(it, t)) } },
                onSearch = { vm.open(Route.EdtSearch) },
                onMenu = { vm.open(Route.Menu(it)) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdtTimetableScreen(vm: MainViewModel, dept: String, target: Target, week: IsoWeek?) {
    val evm: EdtViewModel = viewModel(key = "edt-$dept-$target-${week?.year}-${week?.week}")
    LaunchedEffect(dept, target) { evm.bind(dept, target, week) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { evm.refreshOnResume() }
    DisposableEffect(Unit) { onDispose { evm.refreshFailed = false } }
    EdtScaffold(vm, "Emploi du temps", failed = evm.refreshFailed) {
        TimetableView(
            evm,
            onChangeTarget = null,
            onOpenTimetable = { t, w -> vm.open(Route.EdtTimetable(dept, t, w)) },
            onOpenLister = { t -> vm.open(Route.EdtLister(dept, t)) },
            onSearch = { vm.open(Route.EdtSearch) },
            onMenu = { vm.open(Route.Menu(it)) },
        )
    }
}

@Composable
fun EdtListerScreen(vm: MainViewModel, dept: String, target: Target) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    EdtScaffold(vm, "Prochains cours") {
        EdtLister(
            client, dept, target,
            own = vm.prefs.edtGroup?.takeIf { target is Target.Module && vm.prefs.edtDept == dept },
            onWeek = { vm.open(Route.EdtTimetable(dept, target, null)) },
            onTimetable = { t, w -> vm.open(Route.EdtTimetable(dept, t, w)) },
            onLister = { t -> vm.open(Route.EdtLister(dept, t)) },
        )
    }
}

@Composable
fun EdtSearchScreen(vm: MainViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    val prefs = remember { fr.scodocprime.app.data.Prefs(ctx) }
    EdtScaffold(vm, "Chercher") {
        EdtSearch(client, prefs.edtDept) { d, t -> vm.open(Route.EdtTimetable(d, t, null)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdtScaffold(vm: MainViewModel, title: String, failed: Boolean = false, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
                actions = { if (failed) RefreshFailed() },
            )
        },
    ) { pad ->
        EdtSurface(Modifier.padding(pad)) { content() }
    }
}

@Composable
fun RefreshFailed() {
    Text(
        "Échec du refresh", color = if (LocalContentColor.current.luminance() > 0.5f) Color(0xFFFF4D45) else Color(0xFFC62020), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.widthIn(max = 62.dp).padding(end = 4.dp),
    )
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
