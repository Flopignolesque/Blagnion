package fr.scodocprime.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import fr.scodocprime.app.data.semNames

@Composable
fun MainScreen(vm: MainViewModel, sites: fr.scodocprime.app.ui.site.SiteWebViews = remember { fr.scodocprime.app.ui.site.SiteWebViews() }) {
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != Tab.Home) { vm.back() }
    NotificationPermission((vm.notifEnabled || vm.mailNotif) && vm.askSaveCreds == null)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        vm.onForeground()
        vm.prefetchEdt()
        vm.checkUpdateDaily()
    }
    UpdateDialogs(vm)

    val trans = LocalAppTheme.current.transition
    val pages = rememberSaveableStateHolder()
    ForgetClosedPages(pages, vm.stack)
    androidx.compose.animation.AnimatedContent(
        targetState = vm.stack,
        transitionSpec = { themedTransition(trans, forward = targetState.size >= initialState.size) },
        contentKey = { it.lastOrNull() },
        label = "pages",
    ) { stack ->
    androidx.compose.runtime.CompositionLocalProvider(LocalSpectrumOrder provides remember { SpectrumOrder() }) {
    if (stack.isEmpty()) {
        pages.SaveableStateProvider("onglets") { Tabs(vm, sites) }
        return@CompositionLocalProvider
    }
    val bar = remember { NavDragState() }
    Scaffold(
        bottomBar = { BottomTabs(bar, vm.navLayout, vm.litTab, vm.litPage, false, vm.unreadCount, onOpen = { vm.openNav(it) }, onMore = { vm.openMore() }, onChange = { vm.updateNav(it) }) },
    ) { pad ->
    androidx.compose.foundation.layout.Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
    pages.SaveableStateProvider(pageKey(stack.lastIndex, stack.last())) {
    when (val r = stack.last()) {
        is Route.ModuleDetail -> ModuleDetailScreen(vm, r)
        is Route.UeDetail -> UeDetailScreen(vm, r.code)
        Route.Settings -> SettingsScreen(vm)
        Route.Themes -> ThemesScreen(vm)
        is Route.Simulator -> SimulatorScreen(vm, r.ueCode)
        is Route.EdtTimetable -> fr.scodocprime.app.ui.edt.EdtTimetableScreen(vm, r.dept, r.target, r.week, r.day)
        is Route.EdtLister -> fr.scodocprime.app.ui.edt.EdtListerScreen(vm, r.dept, r.target)
        is Route.Menu -> fr.scodocprime.app.ui.edt.MenuScreen(r.date)
        Route.EdtSearch -> fr.scodocprime.app.ui.edt.EdtSearchScreen(vm)
    }
    }
    }
    }
    }
    }

    vm.askSaveCreds?.let { c ->
        AlertDialog(
            onDismissRequest = { vm.dismissSaveCreds(false) },
            properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false),
            title = { Text("Enregistrer tes identifiants\u00A0?") },
            text = {
                Text(
                    "Compte\u00A0: ${c.user}\n\nIls sont chiffrés et restent uniquement sur ce téléphone. " +
                        "Grâce à eux, l'appli se reconnecte toute seule quand ta session expire. Sans eux, les notifs de nouvelles notes s'arrêtent à ce moment-là." +
                        if (vm.hasCreds) "\n\nDans les deux cas, ceux de «\u00A0${vm.savedUser}\u00A0» seront effacés." else "",
                )
            },
            confirmButton = { TextButton(onClick = { vm.dismissSaveCreds(true) }) { Text("Enregistrer") } },
            dismissButton = { TextButton(onClick = { vm.dismissSaveCreds(false) }) { Text("Non merci") } },
        )
    }
}

private fun pageKey(depth: Int, r: Route) = "$depth $r"

@Composable
private fun ForgetClosedPages(pages: SaveableStateHolder, stack: List<Route>) {
    val open = stack.mapIndexed { i, r -> pageKey(i, r) }
    var known by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        (known - open.toSet()).forEach { pages.removeState(it) }
        known = open
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Tabs(vm: MainViewModel, sites: fr.scodocprime.app.ui.site.SiteWebViews) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        val msg = vm.message ?: return@LaunchedEffect
        try {
            snackbar.showSnackbar(msg)
        } finally {
            if (vm.message == msg) vm.message = null
        }
    }
    LaunchedEffect(vm.historyCleared) {
        if (!vm.historyCleared) return@LaunchedEffect
        val r = snackbar.showSnackbar("Historique effacé", actionLabel = "Annuler", duration = androidx.compose.material3.SnackbarDuration.Short)
        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoClearHistory()
    }
    val drag = remember { NavDragState() }
    NavCustomizer(
        drag, vm.navLayout, vm.navEditing,
        onEdit = { vm.startNavEdit() },
        onChange = { vm.updateNav(it) },
        onHomeFixed = { vm.message = "Accueil reste toujours dans la barre" },
    ) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val v = LocalAppTheme.current.vocab
                    CapFont { androidx.compose.foundation.layout.Column {
                    Text(
                        when (vm.tab) {
                            Tab.Home -> v.appTitle
                            Tab.Notes -> v.tabs[1]
                            Tab.News -> v.tabs[2]
                            Tab.Absences -> v.tabs[3]
                            Tab.Edt -> v.edtTab
                            Tab.Mail -> "Mails"
                            Tab.Iris -> "Iris"
                            Tab.Exams -> "Examens"
                            Tab.More -> if (vm.navEditing) "Personnaliser" else "Plus"
                        },
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when (vm.tab) {
                        Tab.Home, Tab.Notes, Tab.News, Tab.Absences ->
                            Freshness(vm.shownCheck.takeIf { it > 0 }, vm.error != null || vm.sessionProblem != null, vm.loading) { vm.backToTop() }
                        Tab.Edt, Tab.Exams -> vm.edtFresh[vm.tab]?.let { Freshness(it.at, it.failed, it.busy) }
                        else -> {}
                    }
                    } }
                },
                actions = {
                    if (vm.navEditing) {
                        NavEditActions(onReset = { vm.updateNav(fr.scodocprime.app.data.NavLayout.DEFAULT) }, onDone = { vm.stopNavEdit() })
                        return@TopAppBar
                    }
                    if (vm.tab == Tab.News && vm.unreadCount > 0) {
                        IconButton(onClick = { vm.markAllRead() }) { Icon(Icons.Default.Done, "Tout marquer comme lu") }
                    }
                    if (vm.tab != Tab.News) IconButton(onClick = { vm.openNews() }) {
                        BadgedBox(badge = { CountBadge(vm.unreadCount) }) { Icon(Icons.Default.Notifications, LocalAppTheme.current.vocab.tabs[2]) }
                    }
                    if (vm.tab != Tab.More && (vm.tab != Tab.Edt && vm.tab != Tab.Exams || vm.edtFresh[vm.tab] != null)) IconButton(onClick = {
                        when (vm.tab) {
                            Tab.Edt, Tab.Exams -> vm.refreshEdt()
                            Tab.Mail -> vm.mailRefreshTick++
                            Tab.Iris -> vm.irisRefreshTick++
                            else -> vm.refresh()
                        }
                    }) { Icon(Icons.Default.Refresh, "Actualiser") }
                    IconButton(onClick = { vm.open(Route.Settings) }) { Icon(Icons.Default.Settings, "Paramètres") }
                },
            )
        },
        bottomBar = { BottomTabs(drag, vm.navLayout, vm.litTab, null, vm.navEditing, vm.unreadCount, onOpen = { vm.openNav(it) }, onMore = { vm.openMore() }, onChange = { vm.updateNav(it) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val trans = LocalAppTheme.current.transition
        val pages = rememberSaveableStateHolder()
        androidx.compose.animation.AnimatedContent(
            targetState = vm.tab,
            transitionSpec = { themedTransition(trans, forward = targetState.ordinal >= initialState.ordinal) },
            label = "onglets",
            modifier = Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize(),
        ) { tab ->
            pages.SaveableStateProvider(tab.name) { TabPage(vm, sites, drag, tab) }
        }
    }
    }
}

@Composable
private fun TabPage(vm: MainViewModel, sites: fr.scodocprime.app.ui.site.SiteWebViews, drag: NavDragState, tab: Tab) {
    when (tab) {
        Tab.Edt -> fr.scodocprime.app.ui.edt.EdtTab(vm)
        Tab.Exams -> fr.scodocprime.app.ui.edt.ExamsTab(vm)
        Tab.More -> MoreGrid(drag, vm.navLayout, vm.navEditing, vm.unreadCount, onOpen = { vm.openNav(it) }, onChange = { vm.updateNav(it) })
        Tab.Mail -> {
            LaunchedEffect(Unit) { vm.mailsSeen() }
            fr.scodocprime.app.ui.site.SiteTab(sites.get("mail", fr.scodocprime.app.ui.site.MAIL_URL), vm, vm.mailRefreshTick)
        }
        Tab.Iris -> fr.scodocprime.app.ui.site.SiteTab(sites.get("iris", fr.scodocprime.app.ui.site.IRIS_URL), vm, vm.irisRefreshTick)
        Tab.Home, Tab.Notes, Tab.News, Tab.Absences -> NotesPage(vm, tab)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesPage(vm: MainViewModel, tab: Tab) {
    val list = rememberLazyListState()
    val asked = vm.topAsked[tab] ?: 0
    var done by rememberSaveable { mutableIntStateOf(asked) }
    LaunchedEffect(asked) {
        if (done == asked) return@LaunchedEffect
        done = asked
        list.animateScrollToItem(0)
    }
    val notices = listOf(vm.updateCard.takeIf { tab == Tab.Home }, vm.sessionProblem, vm.error, vm.semestres.size > 1)
    val shown = remember { arrayOf(notices) }
    SideEffect {
        if (shown[0] == notices) return@SideEffect
        shown[0] = notices
        Snapshot.withoutReadObservation {
            if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        }
    }
    val minute = fr.scodocprime.app.ui.edt.rememberNow()
    val now = remember(minute) { System.currentTimeMillis() }
    val prState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = false,
        onRefresh = { vm.refresh() },
        modifier = Modifier.fillMaxSize(),
        state = prState,
        indicator = {
            ThemedRefreshIndicator(false, prState.distanceFraction, Modifier.align(androidx.compose.ui.Alignment.TopCenter))
        },
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalSpectrumOrder provides remember { SpectrumOrder(if (tab == Tab.Home) 1 else 0) }) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (tab == Tab.Home) vm.updateCard?.let { u ->
                    item(key = "update") { CardSlot(6) { UpdateCard(u, onDownload = { vm.startUpdate(u) }, onLater = { vm.snoozeUpdate() }) } }
                }
                vm.sessionProblem?.let { p -> item(key = "session") { SessionBanner(p) { vm.reconnect() } } }
                vm.error?.let { msg -> item(key = "error") { ErrorCard(msg) } }
                if (tab != Tab.News) semestreChips(vm)
                when (tab) {
                    Tab.Home -> homeTab(vm, now)
                    Tab.Notes -> notesTab(vm)
                    Tab.News -> newsTab(vm, now)
                    Tab.Absences -> absencesTab(vm)
                    Tab.Edt, Tab.Mail, Tab.Iris, Tab.Exams, Tab.More -> {}
                }
            }
        }
    }
}

private fun LazyListScope.semestreChips(vm: MainViewModel) {
    if (vm.semestres.size <= 1) return
    item(key = "sems") {
        val names = remember(vm.semestres) { semNames(vm.semestres) }
        val row = rememberLazyListState()
        LaunchedEffect(vm.semestres, vm.selected) {
            val i = vm.semestres.indexOfFirst { it.id == vm.selected }
            if (i >= 0 && row.layoutInfo.visibleItemsInfo.none { it.index == i && it.offset >= 0 && it.offset + it.size <= row.layoutInfo.viewportEndOffset }) row.scrollToItem(i)
        }
        LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.semestres, key = { it.id }) { s ->
                FilterChip(
                    selected = s.id == vm.selected,
                    onClick = { vm.selectSemestre(s.id) },
                    label = { Text(names[s.id].orEmpty(), Modifier.widthIn(max = 240.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    colors = chipColors(),
                )
            }
        }
    }
}

@Composable
private fun NotificationPermission(enabled: Boolean) {
    if (Build.VERSION.SDK_INT < 33 || !enabled) return
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
