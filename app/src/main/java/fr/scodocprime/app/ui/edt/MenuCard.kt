package fr.scodocprime.app.ui.edt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.scodocprime.app.edt.CROUS_RESTAURANT
import fr.scodocprime.app.edt.DayMenu
import fr.scodocprime.app.ui.CutleryIcon

private val MAIN = Regex("traditionnel|plat", RegexOption.IGNORE_CASE)

@Composable
fun MenuCard(day: DayMenu, restaurant: String = CROUS_RESTAURANT, onMore: () -> Unit) {
    val bg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f).compositeOver(MaterialTheme.colorScheme.background)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (meal in day.meals) {
            val main = meal.sections.filter { MAIN.containsMatchIn(it.title) }
            val all = main.isEmpty()
            val shown = if (all) meal.sections else main
            MealTitle(restaurant, meal.title, bg)
            for (s in shown) {
                if (all) Text(s.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                for (i in s.items) Text("• $i", fontSize = 14.sp)
            }
        }
        TextButton(onClick = onMore, modifier = Modifier.offset(x = (-12).dp)) { Text("Voir tout le menu") }
    }
}

@Composable
internal fun MealTitle(restaurant: String, meal: String, on: Color = MaterialTheme.colorScheme.background) {
    val muted = edtMuted(on)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(CutleryIcon, null, Modifier.size(18.dp), tint = muted)
        Text(restaurant, fontWeight = FontWeight.Bold)
        Text(meal, color = muted)
    }
}
