package fr.scodocprime.app.ui.edt

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.CROUS_RESTAURANT
import fr.scodocprime.app.edt.DayMenu
import fr.scodocprime.app.edt.Meal
import fr.scodocprime.app.edt.MenuCourse
import fr.scodocprime.app.edt.MenuSection
import fr.scodocprime.app.edt.addWeeks
import fr.scodocprime.app.edt.dateOf
import fr.scodocprime.app.edt.dayRefOf
import fr.scodocprime.app.edt.formatLongDay
import fr.scodocprime.app.edt.isoWeekOf
import fr.scodocprime.app.edt.menuFor
import fr.scodocprime.app.edt.menuRows
import fr.scodocprime.app.edt.menuWeekDays
import fr.scodocprime.app.edt.nextMenuDay
import fr.scodocprime.app.edt.stepMenuDay
import java.time.LocalDate

@Composable
fun MenuScreen(start: LocalDate) {
    val ctx = LocalContext.current
    val client = remember { EdtViewModel.sharedClient(ctx) }
    var menu by remember { mutableStateOf<List<DayMenu>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        menu = null
        menu = client.crousMenu()
    }
    EdtScaffold("Resto U'") { MenuPage(menu, start, rememberNow().toLocalDate()) { attempt++ } }
}

@Composable
fun MenuPage(menu: List<DayMenu>?, start: LocalDate, today: LocalDate, onRetry: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(start) }
    var dir by remember { mutableIntStateOf(0) }
    var moved by rememberSaveable { mutableStateOf(false) }
    val known = menu ?: emptyList()
    fun go(d: LocalDate) {
        dir = d.compareTo(date).coerceIn(-1, 1)
        date = d
        moved = true
    }
    LaunchedEffect(menu) {
        if (!moved && date.dayOfWeek.value > 5 && menu != null && menuFor(menu, date) == null) nextMenuDay(menu, date)?.let { date = it }
    }
    val step = { n: Int -> go(stepMenuDay(known, date, n)) }
    val week = isoWeekOf(date)
    val days = menuWeekDays(known, week)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Jour précédent") }
            Text(
                formatLongDay(date).replaceFirstChar { it.uppercase() },
                modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 18.sp,
            )
            IconButton(onClick = { step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Jour suivant") }
        }
        DayStrip(
            week, days, dayRefOf(date), if (menu == null) null else days.filter { menuFor(known, dateOf(week, it)) != null }.toSet(), today,
            short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP,
            onSelect = { go(dateOf(week, it)) },
            onSwipeWeek = { n ->
                val w = addWeeks(week, n)
                go(dateOf(w, dayRefOf(date).takeIf { it in menuWeekDays(known, w) } ?: menuWeekDays(known, w).last()))
            },
        )
        Box(Modifier.fillMaxSize().swipe { step(it) }) {
            AnimatedContent(
                targetState = date,
                transitionSpec = {
                    val d = dir
                    if (d == 0) fadeIn() togetherWith fadeOut()
                    else (slideInHorizontally { it * d / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it * d / 4 } + fadeOut())
                },
                label = "menu",
            ) { shown ->
                val day = menuFor(known, shown)
                when {
                    menu == null -> Skeletons()
                    menu.isEmpty() -> StateBox {
                        Text("Menu indisponible", fontWeight = FontWeight.Bold)
                        Text("Le site du Crous ne répond pas ou n'a rien publié.", color = edtMuted(), textAlign = TextAlign.Center)
                        Button(onClick = onRetry) { Text("Réessayer") }
                    }
                    day == null -> StateBox {
                        Text("Pas de menu publié pour ce jour", fontWeight = FontWeight.Bold)
                        val next = nextMenuDay(menu, shown) ?: menu.maxOf { it.date }
                        OutlinedButton(onClick = { go(next) }) { Text("Voir le ${formatLongDay(next).lowercase()}") }
                        if (today != shown && menuFor(menu, today) != null && next != today) {
                            TextButton(onClick = { go(today) }) { Text("Aujourd'hui") }
                        }
                    }
                    else -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { for (meal in day.meals) MealView(meal) }
                }
            }
        }
    }
}

@Composable
private fun MealView(meal: Meal) {
    MealTitle(CROUS_RESTAURANT, meal.title)
    for ((course, sections) in menuRows(meal)) CourseRow(course, sections)
    if (meal.subjectToChange) Text("Sous réserve de changement.", color = edtMuted(), fontSize = 13.sp)
}

@Composable
private fun CourseRow(course: MenuCourse, sections: List<MenuSection>) {
    val col = edtColors(course.label)
    val fg = Color(col.fg)
    val accent = Color(col.accent)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).background(Color(col.bg))) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(course.label, color = col.ink(), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (sections.isEmpty()) Text("Non précisé", color = fg.copy(alpha = 0.7f), fontSize = 14.sp)
            for (s in sections) {
                if (sections.size > 1) Text(s.title, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                for (i in s.items) Text(i, color = fg, fontSize = 15.sp)
            }
        }
    }
}
