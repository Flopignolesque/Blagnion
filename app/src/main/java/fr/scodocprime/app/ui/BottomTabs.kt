package fr.scodocprime.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.data.NavItem
import fr.scodocprime.app.data.NavLayout
import fr.scodocprime.app.data.NavSlot
import kotlin.math.floor
import kotlin.math.roundToInt

const val NAV_HOLD_MS = 1200L
private const val GRID_COLS = 4
private val CELL_H = 108.dp

val NavItem.label: String
    get() = when (this) {
        NavItem.Home -> "Accueil"
        NavItem.Notes -> "Notes"
        NavItem.Edt -> "EDT"
        NavItem.Mail -> "Mails"
        NavItem.Absences -> "Absences"
        NavItem.Iris -> "Iris"
        NavItem.News -> "Notes récentes"
        NavItem.Settings -> "Paramètres"
        NavItem.Exams -> "Examens"
        NavItem.Simulator -> "Simulateur"
        NavItem.Menu -> "Resto U'"
    }

val NavItem.barLabel: String get() = if (this == NavItem.News) "Récentes" else label

private val AbsenceIcon: ImageVector by lazy {
    ImageVector.Builder("Absences", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes(
                "M9.31 17l2.44-2.44L14.19 17l1.06-1.06-2.44-2.44 2.44-2.44L14.19 10l-2.44 2.44L9.31 10l-1.06 1.06 2.44 2.44-2.44 2.44L9.31 17z" +
                    "M19 3h-1V1h-2v2H8V1H6v2H5c-1.11 0-1.99.9-1.99 2L3 19c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H5V8h14v11z",
            ),
            fill = SolidColor(Color.Black),
        )
        .build()
}

private val SchoolIcon: ImageVector by lazy {
    ImageVector.Builder("Iris", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M5 13.18v4L12 21l7-3.82v-4L12 17l-7-3.82zM12 3L1 9l11 6 9-4.91V17h2V9L12 3z"), fill = SolidColor(Color.Black))
        .build()
}

internal val CutleryIcon: ImageVector by lazy {
    ImageVector.Builder("Menu", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes("M11 9H9V2H7v7H5V2H3v7c0 2.12 1.66 3.84 3.75 3.97V22h2.5v-9.03C11.34 12.84 13 11.12 13 9V2h-2v7zm5-3v8h2.5v8H21V2c-2.76 0-5 2.24-5 4z"),
            fill = SolidColor(Color.Black),
        )
        .build()
}

private val CalculatorIcon: ImageVector by lazy {
    ImageVector.Builder("Simulateur", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes(
                "M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-5.97 4.06L14.09 6l1.41 1.41L16.91 6l1.06 1.06-1.41 1.41 1.41 1.41-1.06 1.06-1.41-1.4-1.41 1.41-1.06-1.06 1.41-1.41-1.41-1.42z" +
                    "M6.25 7.72h5v1.5h-5v-1.5zM11.5 16h-2v2H8v-2H6v-1.5h2v-2h1.5v2h2V16zm6.5 1.25h-5v-1.5h5v1.5zm0-2.5h-5v-1.5h5v1.5z",
            ),
            fill = SolidColor(Color.Black), pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        )
        .build()
}

private val NavItem.icon: ImageVector
    get() = when (this) {
        NavItem.Home -> Icons.Default.Home
        NavItem.Notes -> Icons.AutoMirrored.Filled.List
        NavItem.Edt -> Icons.Default.DateRange
        NavItem.Mail -> Icons.Default.Email
        NavItem.Absences -> AbsenceIcon
        NavItem.Iris -> SchoolIcon
        NavItem.News -> Icons.Default.Notifications
        NavItem.Settings -> Icons.Default.Settings
        NavItem.Exams -> Icons.Default.Create
        NavItem.Simulator -> CalculatorIcon
        NavItem.Menu -> CutleryIcon
    }

val NavItem.tab: Tab?
    get() = when (this) {
        NavItem.Home -> Tab.Home
        NavItem.Notes -> Tab.Notes
        NavItem.Edt -> Tab.Edt
        NavItem.Mail -> Tab.Mail
        NavItem.Absences -> Tab.Absences
        NavItem.Iris -> Tab.Iris
        NavItem.News -> Tab.News
        NavItem.Settings, NavItem.Simulator, NavItem.Menu -> null
        NavItem.Exams -> Tab.Exams
    }

class NavDragState {
    internal var container: LayoutCoordinates? = null
    internal var bar: LayoutCoordinates? = null
    internal var grid: LayoutCoordinates? = null
    internal var rows = 1
    internal val items = HashMap<NavItem, LayoutCoordinates>()

    var dragging by mutableStateOf<NavItem?>(null)
        internal set
    var pos by mutableStateOf(Offset.Zero)
        internal set
    var preview by mutableStateOf<NavLayout?>(null)
        internal set

    private fun origin(c: LayoutCoordinates?): Offset? {
        val root = container?.takeIf { it.isAttached } ?: return null
        return c?.takeIf { it.isAttached }?.let { root.localPositionOf(it, Offset.Zero) }
    }

    internal fun hit(p: Offset): NavItem? = items.entries.firstOrNull { (_, c) ->
        val o = origin(c) ?: return@firstOrNull false
        p.x >= o.x && p.y >= o.y && p.x < o.x + c.size.width && p.y < o.y + c.size.height
    }?.key

    internal fun slotAt(p: Offset, item: NavItem, base: NavLayout, cellH: Float): NavSlot? {
        val b = origin(bar)
        if (b != null && p.y >= b.y) {
            val count = when {
                item in base.bar -> base.bar.size
                base.bar.size < NavLayout.MAX_BAR -> base.bar.size + 1
                else -> NavLayout.MAX_BAR
            }
            val i = floor((p.x - b.x) / (bar!!.size.width / (count + 1f))).toInt()
            if (i >= count && item !in base.bar && base.bar.size >= NavLayout.MAX_BAR) return null
            return NavSlot.Bar(i.coerceIn(0, count - 1))
        }
        val g = origin(grid) ?: return null
        val col = floor((p.x - g.x) / (grid!!.size.width / GRID_COLS.toFloat())).toInt().coerceIn(0, GRID_COLS - 1)
        val row = floor((p.y - g.y) / cellH).toInt().coerceIn(0, rows - 1)
        return NavSlot.Grid(row * GRID_COLS + col)
    }
}

@Composable
fun NavCustomizer(
    state: NavDragState,
    layout: NavLayout,
    editing: Boolean,
    onEdit: () -> Unit,
    onChange: (NavLayout) -> Unit,
    onHomeFixed: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val cellH = with(LocalDensity.current) { CELL_H.toPx() }
    val curLayout by rememberUpdatedState(layout)
    val curEditing by rememberUpdatedState(editing)
    val edit by rememberUpdatedState(onEdit)
    val change by rememberUpdatedState(onChange)
    val homeFixed by rememberUpdatedState(onHomeFixed)
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { state.container = it }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val item = state.hit(down.position) ?: return@awaitEachGesture
                    if (curEditing) {
                        down.consume()
                    } else {
                        val ended = withTimeoutOrNull(NAV_HOLD_MS) {
                            while (true) {
                                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                                if (c == null || !c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                            }
                            true
                        }
                        if (ended != null) return@awaitEachGesture
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        edit()
                    }
                    val base = curLayout
                    var slot: NavSlot? = null
                    var moved = false
                    try {
                        state.pos = down.position
                        state.preview = base
                        state.dragging = item
                        while (true) {
                            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            val released = !c.pressed && c.previousPressed
                            c.consume()
                            state.pos = c.position
                            if (!moved && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            if (moved) {
                                val next = state.slotAt(c.position, item, base, cellH)
                                if (next != slot) {
                                    slot = next
                                    val p = next?.let { base.move(item, it) } ?: base
                                    if (p != state.preview) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    state.preview = p
                                }
                            }
                            if (released) {
                                val result = state.preview ?: base
                                val s = slot
                                if (result != base) change(result)
                                else if (moved && s != null && blockedByHome(item, s, base)) homeFixed()
                                break
                            }
                            if (!c.pressed) break
                        }
                    } finally {
                        state.dragging = null
                        state.preview = null
                    }
                }
            },
    ) {
        content()
        state.dragging?.let { item ->
            val half = with(LocalDensity.current) { 34.dp.toPx() }
            Surface(
                Modifier
                    .offset { IntOffset((state.pos.x - half).roundToInt(), (state.pos.y - half * 1.5f).roundToInt()) }
                    .size(68.dp)
                    .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f }
                    .testTag("nav-drag"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 1f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 10.dp,
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(item.icon, null, Modifier.size(30.dp)) }
            }
        }
    }
}

private fun blockedByHome(item: NavItem, slot: NavSlot, base: NavLayout): Boolean = when (slot) {
    is NavSlot.Grid -> item == NavItem.Home
    is NavSlot.Bar -> item !in base.bar && base.bar.size >= NavLayout.MAX_BAR && base.bar.getOrNull(slot.index) == NavItem.Home
}

@Composable
private fun wiggle(on: Boolean, seed: Int): Modifier {
    if (!on) return Modifier
    val t = rememberInfiniteTransition(label = "wiggle")
    val a by t.animateFloat(
        initialValue = -2.2f, targetValue = 2.2f,
        animationSpec = infiniteRepeatable(tween(150 + seed * 11), RepeatMode.Reverse),
        label = "angle",
    )
    return Modifier.graphicsLayer { rotationZ = a }
}

@Composable
private fun NavIcon(item: NavItem, unread: Int, modifier: Modifier = Modifier) {
    BadgedBox(badge = { if (item == NavItem.News) CountBadge(unread) }) {
        Icon(item.icon, null, modifier)
    }
}

@Composable
fun BottomTabs(state: NavDragState, layout: NavLayout, tab: Tab, page: NavItem?, editing: Boolean, unread: Int, onOpen: (NavItem) -> Unit, onMore: () -> Unit, onChange: (NavLayout) -> Unit) {
    val shown = state.preview ?: layout
    NavigationBar(Modifier.onGloballyPositioned { state.bar = it }, containerColor = navBarColor()) {
        shown.bar.forEachIndexed { i, item ->
            key(item) {
                NavigationBarItem(
                    selected = !editing && if (page != null) item == page else item.tab == tab,
                    onClick = { if (!editing) onOpen(item) },
                    icon = { Box(wiggle(editing, item.ordinal)) { NavIcon(item, unread) } },
                    label = { CapFont { Text(item.barLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    colors = navItemColors(i, shown.bar.size + 1),
                    modifier = Modifier
                        .testTag("bar-${item.id}")
                        .semantics {
                            if (item != NavItem.Home) customActions = listOf(CustomAccessibilityAction("Retirer de la barre du bas") {
                                val free = layout.cells.indexOfFirst { it == null }
                                onChange(layout.move(item, NavSlot.Grid(if (free >= 0) free else layout.cells.size)))
                                true
                            })
                        }
                        .onGloballyPositioned { state.items[item] = it }
                        .alpha(if (state.dragging == item) 0.25f else 1f),
                )
            }
        }
        NavigationBarItem(
            selected = page == null && (tab == Tab.More || layout.bar.none { it.tab == tab }),
            onClick = onMore,
            icon = { Icon(Icons.Default.Menu, null) },
            label = { CapFont { Text("Plus", maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            colors = navItemColors(shown.bar.size, shown.bar.size + 1),
        )
    }
}

@Composable
fun NavEditActions(onReset: () -> Unit, onDone: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Remettre les icônes d'origine\u00A0?") },
        text = { Text("La barre du bas et la page Plus reprennent leur disposition de départ.") },
        confirmButton = { TextButton(onClick = { ask = false; onReset() }) { Text("Remettre") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Annuler") } },
    )
    TextButton(onClick = { ask = true }) { Text("Réinitialiser") }
    TextButton(onClick = onDone) { Text("Terminé", fontWeight = FontWeight.Bold) }
}

@Composable
fun MoreGrid(state: NavDragState, layout: NavLayout, editing: Boolean, unread: Int, onOpen: (NavItem) -> Unit, onChange: (NavLayout) -> Unit) {
    val shown = state.preview ?: layout
    Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val cellW = maxWidth / GRID_COLS
            val rows = maxOf((maxHeight / CELL_H).toInt(), (layout.cells.size + GRID_COLS - 1) / GRID_COLS, 1)
            SideEffect { state.rows = rows }
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = !editing)) {
                Box(Modifier.fillMaxWidth().height(CELL_H * rows).onGloballyPositioned { state.grid = it }) {
                    if (editing) repeat(rows * GRID_COLS) { i ->
                        if (shown.cells.getOrNull(i) == null) {
                            Box(Modifier.offset(x = cellW * (i % GRID_COLS), y = CELL_H * (i / GRID_COLS)).width(cellW).height(CELL_H), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)))
                            }
                        }
                    }
                    shown.cells.forEachIndexed { i, item ->
                        if (item != null) key(item) {
                            val target = with(LocalDensity.current) {
                                IntOffset((cellW * (i % GRID_COLS)).roundToPx(), (CELL_H * (i / GRID_COLS)).roundToPx())
                            }
                            val at by animateIntOffsetAsState(target, label = "case")
                            Column(
                                Modifier
                                    .offset { at }
                                    .width(cellW).height(CELL_H)
                                    .testTag("grid-${item.id}")
                                    .semantics {
                                        customActions = listOf(CustomAccessibilityAction("Mettre dans la barre du bas") {
                                            onChange(layout.move(item, NavSlot.Bar(layout.bar.size.coerceAtMost(NavLayout.MAX_BAR - 1))))
                                            true
                                        })
                                    }
                                    .onGloballyPositioned { state.items[item] = it }
                                    .alpha(if (state.dragging == item) 0.25f else 1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(enabled = !editing) { onOpen(item) }
                                    .then(wiggle(editing, item.ordinal)),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            ) {
                                androidx.compose.runtime.CompositionLocalProvider(LocalAppTile provides true) {
                                    AppCard(Modifier.size(64.dp), spectrum = item.ordinal) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { NavIcon(item, unread, Modifier.size(28.dp)) }
                                    }
                                }
                                val big = LocalDensity.current.fontScale.coerceAtLeast(1f) / LocalDensity.current.fontScale.coerceIn(1f, 1.15f)
                                Text(
                                    if (cellW < 88.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.15f)) item.barLabel else item.label, style = MaterialTheme.typography.labelMedium,
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize / big, lineHeight = 14.sp, textAlign = TextAlign.Center,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            Text(
                if (editing) "Glisse les icônes où tu veux, ici ou dans la barre du bas" else "Reste appuyé sur une icône pour la déplacer",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
