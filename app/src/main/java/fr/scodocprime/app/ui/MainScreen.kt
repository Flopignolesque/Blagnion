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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
fun MainScreen(vm: MainViewModel) {
    val sites = remember { fr.scodocprime.app.ui.site.SiteWebViews() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sites.destroyAll() } }
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != Tab.Home) { vm.back() }
    NotificationPermission((vm.notifEnabled || vm.mailNotif) && vm.askSaveCreds == null)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        vm.onForeground()
        vm.prefetchEdt()
        vm.checkUpdateDaily()
    }
    UpdateDialogs(vm)

    val trans = LocalAppTheme.current.transition
    androidx.compose.animation.AnimatedContent(
        targetState = vm.stack,
        transitionSpec = { themedTransition(trans, forward = targetState.size >= initialState.size) },
        contentKey = { it.lastOrNull() },
        label = "pages",
    ) { stack ->
    androidx.compose.runtime.CompositionLocalProvider(LocalSpectrumOrder provides remember { SpectrumOrder() }) {
    if (stack.isEmpty()) {
        Tabs(vm, sites)
        return@CompositionLocalProvider
    }
    val bar = remember { NavDragState() }
    Scaffold(
        bottomBar = { BottomTabs(bar, vm.navLayout, vm.tab, false, vm.unreadCount, onOpen = { vm.openNav(it) }, onMore = { vm.openMore() }) },
    ) { pad ->
    androidx.compose.foundation.layout.Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
    when (val r = stack.lastOrNull()) {
        is Route.ModuleDetail -> ModuleDetailScreen(vm, r.code)
        is Route.UeDetail -> UeDetailScreen(vm, r.code)
        Route.Settings -> SettingsScreen(vm)
        Route.Themes -> ThemesScreen(vm)
        is Route.Simulator -> SimulatorScreen(vm, r.ueCode)
        is Route.EdtTimetable -> fr.scodocprime.app.ui.edt.EdtTimetableScreen(vm, r.dept, r.target, r.week)
        is Route.EdtLister -> fr.scodocprime.app.ui.edt.EdtListerScreen(vm, r.dept, r.target)
        is Route.Menu -> fr.scodocprime.app.ui.edt.MenuScreen(vm, r.date)
        Route.EdtSearch -> fr.scodocprime.app.ui.edt.EdtSearchScreen(vm)
        null -> {}
    }
    }
    }
    }
    }

    vm.askSaveCreds?.let { c ->
        AlertDialog(
            onDismissRequest = { vm.dismissSaveCreds(false) },
            title = { Text("Enregistrer tes identifiants ?") },
            text = {
                Text(
                    "Compte : ${c.user}\n\nIls sont chiffrés et restent uniquement sur ce téléphone. " +
                        "Ça permet de te reconnecter tout seul quand la session expire, pour ne rater aucune note.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.dismissSaveCreds(true) }) { Text("Enregistrer") } },
            dismissButton = { TextButton(onClick = { vm.dismissSaveCreds(false) }) { Text("Non merci") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Tabs(vm: MainViewModel, sites: fr.scodocprime.app.ui.site.SiteWebViews) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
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
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    when (vm.tab) {
                        Tab.Home, Tab.Notes, Tab.Absences -> Freshness(androidx.compose.runtime.remember(vm.loading, vm.error) { vm.prefs.lastCheck.takeIf { it > 0 } }, vm.error != null, vm.loading)
                        Tab.Edt, Tab.Exams -> Freshness(vm.edtUpdatedAt, vm.edtRefreshFailed)
                        else -> {}
                    }
                    }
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
                        BadgedBox(badge = {
                            val n = vm.unreadCount
                            if (n > 0) Badge { Text(if (n > 99) "99+" else "$n") }
                        }) { Icon(Icons.Default.Notifications, LocalAppTheme.current.vocab.tabs[2]) }
                    }
                    IconButton(onClick = {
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
        bottomBar = { BottomTabs(drag, vm.navLayout, vm.tab, vm.navEditing, vm.unreadCount, onOpen = { vm.openNav(it) }, onMore = { vm.openMore() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val trans = LocalAppTheme.current.transition
        androidx.compose.animation.AnimatedContent(
            targetState = vm.tab,
            transitionSpec = { themedTransition(trans, forward = targetState.ordinal >= initialState.ordinal) },
            label = "onglets",
            modifier = Modifier.padding(pad).fillMaxSize(),
        ) { tab ->
        if (tab == Tab.Edt) {
            fr.scodocprime.app.ui.edt.EdtTab(vm)
            return@AnimatedContent
        }
        if (tab == Tab.Exams) {
            fr.scodocprime.app.ui.edt.ExamsTab(vm)
            return@AnimatedContent
        }
        if (tab == Tab.More) {
            MoreGrid(
                drag, vm.navLayout, vm.navEditing, vm.unreadCount,
                onOpen = { vm.openNav(it) },
            )
            return@AnimatedContent
        }
        if (tab == Tab.Mail || tab == Tab.Iris) {
            val st = if (tab == Tab.Mail) sites.get("mail", fr.scodocprime.app.ui.site.MAIL_URL) else sites.get("iris", fr.scodocprime.app.ui.site.IRIS_URL)
            fr.scodocprime.app.ui.site.SiteTab(st, vm, if (tab == Tab.Mail) vm.mailRefreshTick else vm.irisRefreshTick)
            return@AnimatedContent
        }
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (tab == Tab.Home) vm.updateCard?.let { u ->
                    item(key = "update") { CardSlot(6) { UpdateCard(u, onDownload = { vm.startUpdate(u) }, onLater = { vm.snoozeUpdate() }) } }
                }
                vm.sessionProblem?.let { p -> item(key = "session") { SessionBanner(p) { vm.reconnect() } } }
                vm.error?.let { msg -> item { ErrorCard(msg) } }
                if (tab != Tab.News) semestreChips(vm)
                when (tab) {
                    Tab.Home -> homeTab(vm)
                    Tab.Notes -> notesTab(vm)
                    Tab.News -> newsTab(vm)
                    Tab.Absences -> absencesTab(vm)
                    Tab.Edt, Tab.Mail, Tab.Iris, Tab.Exams, Tab.More -> {}
                }
            }
            }
        }
        }
    }
    }
}

private fun LazyListScope.semestreChips(vm: MainViewModel) {
    if (vm.semestres.size <= 1) return
    item(key = "sems") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.semestres, key = { it.id }) { s ->
                FilterChip(
                    selected = s.id == vm.selected,
                    onClick = { vm.selectSemestre(s.id) },
                    label = { Text(s.titre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
